#!/usr/bin/env bash
# Oracle Cloud Ubuntu 서버에서 한 번 실행: Docker 설치, 80 포트 개방, 저장소 클론
set -euo pipefail

if ! command -v docker >/dev/null; then
  curl -fsSL https://get.docker.com | sudo sh
  sudo usermod -aG docker "$USER"
fi

# Oracle Ubuntu 이미지는 iptables 기본 규칙이 22번 외 포트를 거부한다
if ! sudo iptables -C INPUT -p tcp --dport 80 -m state --state NEW -j ACCEPT 2>/dev/null; then
  sudo iptables -I INPUT 6 -p tcp --dport 80 -m state --state NEW -j ACCEPT
  sudo netfilter-persistent save
fi

[ -d ~/TFT ] || git clone https://github.com/umsun1/TFT.git ~/TFT

echo "다음: .env와 application.properties 2개를 ~/TFT에 복사한 뒤"
echo "  cd ~/TFT && sudo docker compose up -d --build"
