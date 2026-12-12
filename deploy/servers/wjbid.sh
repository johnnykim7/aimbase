# 우진비드 AWS 서버. 소스와 빌드 도구 없이 이미지와 환경 파일만 있다. 화면은 없다.
# 나중에 생길 AXOPM AWS 와 구분해 wjbid 로 부른다. 값의 뜻은 deploy/servers/chaws.sh 를 본다.
# 대상 이름은 wjbid-sandbox, wjbid-be, wjbid-agent, wjbid-compose 이고 wjbid 만 주면 GROUP 을 차례로 올린다.

LABEL="우진비드 AWS 서버"
HOST="ubuntu@54.116.150.247"
HOST_KEY="$HOME/.ssh/wjbid-prod.pem"
HOST_DIR="/opt/wjbid/aimbase"
COMPOSE="docker-compose.wjbid.yml"
GROUP="sandbox be agent"
# api 는 기동 때 한 번만 문서 해석기의 도구 목록을 받아 두므로 해석기가 먼저 떠 있어야 한다.
BASE_SERVICES="rag-pipeline"
SEND_FILES=""

# api 와 스킬 실행 컨테이너가 같이 읽는 열쇠는 sandbox.env 한 줄이다. api.env 를 실행 컨테이너에 붙이지 않기 위해 따로 둔다.
server_check() {
  case "$1" in
    api|skill-sandbox)
      srv_require "grep -Eq '^SKILL_SANDBOX_API_KEY=.+' sandbox.env" \
        "$HOST_DIR/sandbox.env 에 SKILL_SANDBOX_API_KEY 가 없습니다. 운용 가이드 § 2-8 대로 넣은 뒤 다시 실행하세요."
      ;;
  esac
}

# CR-210: Codex 계정 폴더가 서버에 없으면 docker 가 root 소유로 만들어 실행기 사용자가 로그인 파일을 쓰지 못한다.
# 실행기를 다시 만들기 전에 컨테이너 안에서 실행기 사용자 소유로 맞춘다. 이미 맞으면 바뀌는 것이 없다.
server_before_up() {
  case "$1" in
    aimbase-agent)
      srv_run "cd $HOST_DIR && docker compose run --rm --no-deps --user 0 --entrypoint sh aimbase-agent -c 'chown appuser:appuser /home/appuser/.codex-accounts'"
      ;;
  esac
}
