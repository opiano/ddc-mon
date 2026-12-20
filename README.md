# DDC-MON (SMART BMS / BACnet Web Monitor)

Raspberry Pi에서 동작하는 BACnet/DDC 모니터링 웹 대시보드(`bacnet-web`)와 MQTT 브로커 연동 샘플(`mqtt_sample.c`) 프로젝트입니다.

## 아키텍처

```text
외부 브라우저 ──(HTTPS / WSS, 443)──▶ Nginx ──(내부 WebSocket, 127.0.0.1:9001)──▶ Mosquitto
                                                                                      ▲
                                                  mqtt_sample (로컬 TCP, 127.0.0.1:1883)
```

- **웹 프론트엔드 (`bacnet-web`)**: Vue 3 + Vite + Tailwind CSS + `mqtt.js`
  - `https://` 접속 시 자동으로 `wss://<host>/mqtt`로 연결합니다.
  - 로컬 `http://` 개발 환경에서는 `ws://<hostname>:9001`을 기본값으로 사용합니다.
- **백엔드 샘플 (`mqtt_sample.c`)**: `libmosquitto` 기반으로 `127.0.0.1:1883`에 연결하여 BACnet 오브젝트 데이터를 발행/구독합니다.

---

## 1. Mosquitto 설정 및 반영 (Raspberry Pi)

Nginx에서 TLS(SSL)를 처리하고 로컬 Mosquitto WebSocket(`127.0.0.1:9001`)으로 리버스 프록시하는 구성입니다.

### 설정 파일 수정
```bash
sudo nano /etc/mosquitto/conf.d/default.conf
```

```conf
# 로컬 C 프로그램(mqtt_sample)용 MQTT
# 외부 장비가 TCP 1883으로 직접 접속해야 한다면 0.0.0.0 유지
listener 1883 127.0.0.1
protocol mqtt

# Nginx 리버스 프록시 전용 WebSocket
listener 9001 127.0.0.1
protocol websockets

allow_anonymous true
```

> **참고 (`127.0.0.1` vs `0.0.0.0`)**
> - `127.0.0.1`로 제한하면 외부에서 암호화 없는 `ws://<IP>:9001`로 우회 접속하는 것을 차단하고, Nginx(`wss://`, 443)를 통해서만 접속하도록 강제합니다.
> - 외부 PC나 타 장비(MQTT Explorer 등)가 `1883`으로 직접 붙거나, 개발 중 `ws://<IP>:9001`에 직접 접속해야 하는 경우 해당 리스너를 `0.0.0.0`으로 변경할 수 있습니다.

### 설정 반영 (서비스 재시작 및 상태 확인)
```bash
sudo systemctl restart mosquitto
sudo systemctl status mosquitto
```

---

## 2. SSL/TLS 인증서 발급 (Raspberry Pi)

환경에 따라 아래 두 가지 중 하나를 선택합니다.

### 방법 A: 내부망(사설 IP) 사용 — 자체 서명 인증서
`192.168.0.100` 부분을 실제 Raspberry Pi IP로 변경해서 실행합니다.

```bash
sudo mkdir -p /etc/nginx/ssl
sudo openssl req -x509 -nodes -days 3650 -newkey rsa:2048 \
  -keyout /etc/nginx/ssl/ddc-web.key \
  -out /etc/nginx/ssl/ddc-web.crt \
  -subj "/CN=192.168.0.100" \
  -addext "subjectAltName=IP:192.168.0.100"
sudo chmod 600 /etc/nginx/ssl/ddc-web.key
```

### 방법 B: 공인 도메인 사용 — Let's Encrypt (Certbot)
```bash
sudo apt update && sudo apt install -y certbot python3-certbot-nginx
sudo certbot --nginx -d your-domain.com
```
*(Let's Encrypt 사용 시 아래 Nginx 설정의 인증서 경로를 `/etc/letsencrypt/live/your-domain.com/fullchain.pem`, `privkey.pem`으로 변경합니다.)*

---

## 3. Nginx 설정 및 반영 (Raspberry Pi)

### 설정 파일 작성
```bash
sudo nano /etc/nginx/sites-available/ddc-web
```

```nginx
# HTTP(80) -> HTTPS(443) 자동 리다이렉트
server {
    listen 80;
    server_name _;
    return 301 https://$host$request_uri;
}

server {
    listen 443 ssl;
    server_name _;

    # SSL 인증서 (Let's Encrypt 사용 시 경로 교체)
    ssl_certificate     /etc/nginx/ssl/ddc-web.crt;
    ssl_certificate_key /etc/nginx/ssl/ddc-web.key;
    ssl_protocols       TLSv1.2 TLSv1.3;

    root /var/www/ddc-web;
    index index.html;

    # WSS -> Mosquitto(9001) 리버스 프록시
    location /mqtt {
        proxy_pass http://127.0.0.1:9001;
        proxy_http_version 1.1;
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection "upgrade";
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;

        # WebSocket 연결 유지 시간 및 버퍼링 해제
        proxy_read_timeout 86400s;
        proxy_send_timeout 86400s;
        proxy_buffering off;
    }

    # Vue SPA 라우팅
    location / {
        try_files $uri $uri/ /index.html;
    }

    # 정적 리소스 캐싱
    location ~* \.(js|css|png|jpg|jpeg|gif|ico|svg)$ {
        expires 30d;
        add_header Cache-Control "public, no-transform";
    }
}
```

### 사이트 활성화 및 설정 반영
```bash
# 기본 Nginx 사이트 비활성화 (최초 1회)
sudo rm -f /etc/nginx/sites-enabled/default

# 설정 심볼릭 링크 생성 (최초 1회)
sudo ln -sf /etc/nginx/sites-available/ddc-web /etc/nginx/sites-enabled/ddc-web

# 설정 문법 검사 후 재시작
sudo nginx -t
sudo systemctl restart nginx
```

> 방화벽(`ufw`)을 사용 중인 경우 443 포트를 허용합니다:
> ```bash
> sudo ufw allow 443/tcp
> ```

---

## 4. 웹 앱 빌드 및 Raspberry Pi 배포/반영

### 로컬 PC에서 빌드
```bash
cd bacnet-web
npm install
npm run build
```

빌드 결과물(`bacnet-web/dist/*`)을 Raspberry Pi의 `/home/pi/ddc-web`으로 복사한 뒤, Raspberry Pi에서 아래 명령으로 반영합니다.

```bash
sudo mkdir -p /var/www/ddc-web
sudo rm -rf /var/www/ddc-web/*
sudo cp -r /home/pi/ddc-web/* /var/www/ddc-web/

# Nginx(www-data) 접근 권한 설정
sudo chown -R www-data:www-data /var/www/ddc-web
sudo chmod -R 755 /var/www/ddc-web
```

### 동작 확인
1. 브라우저에서 `https://<라즈베리파이IP>`로 접속합니다. (자체 서명 인증서 사용 시 최초 1회 경고 화면에서 "고급 → 안전하지 않음으로 이동" 선택)
2. 브라우저 개발자 도구(F12 → Console)에서 아래 로그가 출력되면 정상 연결된 것입니다.
   ```text
   Connected to MQTT Broker at wss://<라즈베리파이IP>/mqtt
   ```

---

## 5. C 백엔드 샘플(`mqtt_sample.c`) 빌드 및 실행

Raspberry Pi에서 `libmosquitto-dev` 패키지가 설치되어 있어야 합니다.

```bash
gcc mqtt_sample.c -o mqtt_sample -lmosquitto
./mqtt_sample
```

---

## 6. Android 앱 (Capacitor + GitHub Actions 원격 빌드)

로컬 PC에 Java나 Android SDK를 설치하지 않고, GitHub Actions에서 자동으로 Android APK를 빌드합니다.

- **자동 빌드 트리거**: `main` 브랜치에 `bacnet-web/**` 변경 사항이 push될 때 자동 실행
- **수동 빌드 실행**: GitHub 저장소 → **Actions** 탭 → **Build Android APK** → **Run workflow**
- **APK 다운로드 방법**:
  1. **GitHub Releases (스마트폰 직접 다운로드 권장)**: `https://github.com/opiano/ddc-mon/releases/tag/latest-apk` 에서 `smart-bms-debug.apk` 다운로드 후 설치
  2. **GitHub Actions Artifact**: 완료된 워크플로우 하단의 `smart-bms-debug-apk` 아티팩트 다운로드

### 앱 실행 후 MQTT 연결 참고
- 앱 내 우측 상단 설정(톱니바퀴) 아이콘에서 브로커 URL을 변경할 수 있습니다. (기본값: `wss://192.168.219.127/mqtt`)
- 내부망 자체 서명 인증서(`ddc-web.crt`)로 `wss://`에 연결하는 경우, 안드로이드 보안 정책상 인증서를 먼저 등록해야 합니다.
  - 라즈베리파이의 `/etc/nginx/ssl/ddc-web.crt` 파일을 스마트폰에 복사 → 안드로이드 **설정 → 보안 및 개인정보 보호 → 기타 보안 설정 → 기기에서 인증서 설치 → CA 인증서**에서 등록
- 내부망 테스트용으로 평문 `ws://<라즈베리파이IP>:9001`을 사용할 수도 있습니다. (단, 이 경우 Mosquitto 설정에서 `listener 9001 0.0.0.0` 허용 필요)


