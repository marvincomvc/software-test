#!/usr/bin/env bash
set -euo pipefail

# ─── cores ───────────────────────────────────────────────────────────────────
RED='\033[0;31m'; GREEN='\033[0;32m'; YELLOW='\033[1;33m'; CYAN='\033[0;36m'; NC='\033[0m'

info()    { echo -e "${CYAN}[INFO]${NC}  $*"; }
success() { echo -e "${GREEN}[OK]${NC}    $*"; }
warn()    { echo -e "${YELLOW}[WARN]${NC}  $*"; }
error()   { echo -e "${RED}[ERROR]${NC} $*" >&2; exit 1; }

# ─── configurações ────────────────────────────────────────────────────────────
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
S3_BUCKET="settlement-reconciliation"
S3_ENDPOINT="http://localhost:4566"
KAFKA_TOPIC="settlement.reconciliation.events"
APP_PORT="8080"
WAIT_TIMEOUT=120   # segundos máximos aguardando cada serviço

cd "$SCRIPT_DIR"

# ─── carrega .env se existir ──────────────────────────────────────────────────
if [ -f .env ]; then
  set -o allexport
  # shellcheck disable=SC1091
  source .env
  set +o allexport
  info "Variáveis carregadas de .env"
fi

# ─── pré-requisitos ───────────────────────────────────────────────────────────
check_command() {
  command -v "$1" >/dev/null 2>&1 || error "Comando '$1' não encontrado. Instale e tente novamente."
}
check_command docker
check_command java

if docker compose version >/dev/null 2>&1; then
  COMPOSE_CMD="docker compose"
elif command -v docker-compose >/dev/null 2>&1; then
  COMPOSE_CMD="docker-compose"
else
  error "docker compose ou docker-compose não encontrado."
fi

# ─── aguarda container healthy via docker inspect ─────────────────────────────
# Funciona para containers COM healthcheck definido no docker-compose.
wait_healthy() {
  local container="$1"
  local label="$2"
  local elapsed=0

  info "Aguardando $label..."
  while true; do
    status=$(docker inspect --format '{{.State.Health.Status}}' "$container" 2>/dev/null || echo "not_found")
    case "$status" in
      healthy)
        echo ""; success "$label pronto"; return 0 ;;
      unhealthy)
        echo ""
        warn "Container $container está unhealthy. Logs:"
        docker logs --tail 20 "$container" >&2
        error "Abortando. Verifique os logs acima." ;;
      not_found)
        echo ""; error "Container '$container' não encontrado. Execute '$COMPOSE_CMD up -d' primeiro." ;;
      *)
        echo -n "."; sleep 3; elapsed=$((elapsed + 3))
        [ "$elapsed" -lt "$WAIT_TIMEOUT" ] || {
          echo ""
          warn "Timeout aguardando $label. Últimos logs:"
          docker logs --tail 20 "$container" >&2
          error "Timeout de ${WAIT_TIMEOUT}s esgotado."
        }
        ;;
    esac
  done
}

# ─── aguarda container estar running (sem healthcheck) ────────────────────────
wait_running() {
  local container="$1"
  local label="$2"
  local elapsed=0

  info "Aguardando $label iniciar..."
  until [ "$(docker inspect --format '{{.State.Running}}' "$container" 2>/dev/null)" = "true" ]; do
    echo -n "."; sleep 2; elapsed=$((elapsed + 2))
    [ "$elapsed" -lt "$WAIT_TIMEOUT" ] || error "Timeout aguardando $label (${WAIT_TIMEOUT}s)"
  done
  echo ""; success "$label em execução"
}

# ─── aguarda URL HTTP responder ───────────────────────────────────────────────
wait_http() {
  local label="$1"; local url="$2"; local elapsed=0
  info "Aguardando $label..."
  until curl -sf --max-time 3 "$url" >/dev/null 2>&1; do
    echo -n "."; sleep 3; elapsed=$((elapsed + 3))
    [ "$elapsed" -lt "$WAIT_TIMEOUT" ] || error "Timeout aguardando $label (${WAIT_TIMEOUT}s)"
  done
  echo ""; success "$label disponível"
}

# ─── 1. sobe infraestrutura ───────────────────────────────────────────────────
info "Iniciando serviços Docker (PostgreSQL, Zookeeper, Kafka, LocalStack)..."
$COMPOSE_CMD up -d --remove-orphans
echo ""

# ─── 2. aguarda PostgreSQL ────────────────────────────────────────────────────
wait_healthy "settlement-db" "PostgreSQL"

# ─── 3. aguarda Zookeeper (sem healthcheck — apenas running) ──────────────────
wait_running "settlement-zookeeper" "Zookeeper"
# Pausa extra: Zookeeper precisa de alguns segundos após estar running
sleep 5

# ─── 4. aguarda Kafka ─────────────────────────────────────────────────────────
wait_healthy "settlement-kafka" "Kafka"

# ─── 5. aguarda LocalStack ────────────────────────────────────────────────────
wait_healthy "settlement-localstack" "LocalStack S3"

# ─── 6. cria bucket S3 ────────────────────────────────────────────────────────
info "Verificando bucket S3 '${S3_BUCKET}'..."
if command -v aws >/dev/null 2>&1; then
  if ! aws --endpoint-url="$S3_ENDPOINT" --region us-east-1 --no-cli-pager \
           s3 ls "s3://${S3_BUCKET}" >/dev/null 2>&1; then
    aws --endpoint-url="$S3_ENDPOINT" --region us-east-1 --no-cli-pager \
        s3 mb "s3://${S3_BUCKET}" >/dev/null \
      && success "Bucket '${S3_BUCKET}' criado" \
      || warn "Falha ao criar bucket — a aplicação tentará criar automaticamente"
  else
    success "Bucket '${S3_BUCKET}' já existe"
  fi
else
  warn "AWS CLI não encontrado — a aplicação criará o bucket automaticamente"
fi

# ─── 7. cria tópico Kafka ─────────────────────────────────────────────────────
info "Verificando tópico Kafka '${KAFKA_TOPIC}'..."
TOPIC_LIST=$(docker exec settlement-kafka \
  kafka-topics --bootstrap-server localhost:9092 --list 2>/dev/null || echo "")
if echo "$TOPIC_LIST" | grep -q "^${KAFKA_TOPIC}$"; then
  success "Tópico '${KAFKA_TOPIC}' já existe"
else
  docker exec settlement-kafka \
    kafka-topics --bootstrap-server localhost:9092 \
    --create --topic "$KAFKA_TOPIC" \
    --partitions 3 --replication-factor 1 --if-not-exists >/dev/null 2>&1 \
    && success "Tópico '${KAFKA_TOPIC}' criado" \
    || warn "Não foi possível criar o tópico — será criado automaticamente pela aplicação"
fi

# ─── 8. build ─────────────────────────────────────────────────────────────────
info "Compilando a aplicação (./gradlew bootJar)..."
./gradlew bootJar -q --no-daemon \
  || error "Falha no build. Execute './gradlew bootJar' para ver os detalhes."
success "Build concluído"

JAR_FILE=$(ls build/libs/*.jar 2>/dev/null | grep -v plain | head -1)
[ -n "$JAR_FILE" ] || error "JAR não encontrado em build/libs/"

# ─── 9. (re)inicia a aplicação ────────────────────────────────────────────────
mkdir -p build

if [ -f build/app.pid ]; then
  OLD_PID=$(cat build/app.pid)
  if kill -0 "$OLD_PID" 2>/dev/null; then
    warn "Parando instância anterior (PID $OLD_PID)..."
    kill "$OLD_PID" && sleep 2
  fi
  rm -f build/app.pid
fi

info "Iniciando Settlement Reconciliation Service na porta ${APP_PORT}..."
java -jar "$JAR_FILE" --server.port="$APP_PORT" >> build/app.log 2>&1 &
APP_PID=$!
echo "$APP_PID" > build/app.pid

# ─── 10. aguarda aplicação responder ──────────────────────────────────────────
wait_http "aplicação (porta ${APP_PORT})" \
  "http://localhost:${APP_PORT}/actuator/health"

# ─── 11. resumo ───────────────────────────────────────────────────────────────
echo ""
echo -e "${GREEN}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${NC}"
echo -e "${GREEN}  Settlement Reconciliation Service — ONLINE${NC}"
echo -e "${GREEN}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${NC}"
echo -e "  API:        ${CYAN}http://localhost:${APP_PORT}/api/v1/reconciliation${NC}"
echo -e "  Health:     ${CYAN}http://localhost:${APP_PORT}/actuator/health${NC}"
echo -e "  Swagger:    ${CYAN}http://localhost:${APP_PORT}/swagger-ui.html${NC}"
echo -e "  Kafka:      ${CYAN}localhost:9092${NC}  (tópico: ${KAFKA_TOPIC})"
echo -e "  S3:         ${CYAN}${S3_ENDPOINT}${NC}  (bucket: ${S3_BUCKET})"
echo -e "  PostgreSQL: ${CYAN}localhost:5432/settlement_db${NC}"
echo -e ""
echo -e "  PID app:    ${APP_PID}"
echo -e "  Logs:       tail -f build/app.log"
echo -e "  Parar app:  kill \$(cat build/app.pid)"
echo -e "  Parar tudo: kill \$(cat build/app.pid) && $COMPOSE_CMD down"
echo -e "${GREEN}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${NC}"
