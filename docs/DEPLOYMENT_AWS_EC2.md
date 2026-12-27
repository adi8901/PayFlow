# Deploying PayFlow to AWS EC2

This guide deploys the full PayFlow stack (React frontend, API Gateway, 4 backend microservices, PostgreSQL, Redis, Kafka/Zookeeper, Prometheus, and Grafana) on a single AWS EC2 instance using Docker Compose.

> **Disclaimer:** PayFlow uses simulated payment and refund processors. No real money is transferred.

---

## 1. Provision an EC2 Instance
- **AMI:** Ubuntu Server 22.04 LTS or 24.04 LTS (x86_64)
- **Instance Type:** `t3.large` (2 vCPU, 8 GB RAM) recommended because Kafka + Zookeeper + 5 JVM services + Prometheus/Grafana run concurrently.
- **Storage:** 30 GB gp3 EBS volume.
- **Security Group Inbound Rules:**
  - `22` (SSH) — **Your IP only**
  - `80` / `443` (HTTP/HTTPS) — `0.0.0.0/0` (Frontend & reverse-proxied `/api/`)
  - Optional (restrict to **Your IP only**): `8080` (API Gateway), `3001` (Grafana), `9090` (Prometheus)
  - **Keep closed publicly:** `5432` (PostgreSQL), `6379` (Redis), `9092` (Kafka), `8081`–`8084` (internal services)

---

## 2. Install Docker & Docker Compose
SSH into your instance:
```bash
ssh -i <your-key.pem> ubuntu@<EC2_PUBLIC_IP>

sudo apt-get update && sudo apt-get install -y ca-certificates curl gnupg git
sudo install -m 0755 -d /etc/apt/keyrings
curl -fsSL https://download.docker.com/linux/ubuntu/gpg | sudo gpg --dearmor -o /etc/apt/keyrings/docker.gpg
sudo chmod a+r /etc/apt/keyrings/docker.gpg

echo \
  "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.gpg] https://download.docker.com/linux/ubuntu \
  $(. /etc/os-release && echo "$VERSION_CODENAME") stable" | \
  sudo tee /etc/apt/sources.list.d/docker.list > /dev/null

sudo apt-get update
sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
sudo usermod -aG docker $USER
# Log out and back in so the docker group takes effect
```

---

## 3. Clone Repository & Configure Production `.env`
```bash
git clone <your-repo-url> PayFlow
cd PayFlow
cp .env.example .env
```

Edit `.env` with strong secrets:
```bash
# Generate a strong Base64 256-bit JWT secret
openssl rand -base64 32
```
Set:
- `POSTGRES_PASSWORD=<strong-password>`
- `JWT_SECRET=<generated-base64-secret>`
- `GRAFANA_ADMIN_PASSWORD=<strong-password>`

---

## 4. Build and Start the Full Stack
```bash
docker compose --env-file .env up -d --build
```
Monitor startup:
```bash
docker compose ps
docker compose logs -f payment-service api-gateway
```

---

## 5. Verify Deployment
```bash
# Frontend (serves React app & proxies /api/ to api-gateway)
curl -I http://<EC2_PUBLIC_IP>:3000

# API Gateway health
curl http://<EC2_PUBLIC_IP>:8080/actuator/health

# Prometheus targets
curl http://<EC2_PUBLIC_IP>:9090/api/v1/targets
```

For production port `80`/`443` with TLS, place a host Nginx reverse proxy or AWS Application Load Balancer in front of `localhost:3000` (with Certbot / ACM).

---

## 6. Day-2 Operations
- **Restart a single service after updates:**
  ```bash
  git pull && docker compose up -d --build payment-service
  ```
- **Check Kafka DLT topics:**
  ```bash
  docker exec -it payflow-kafka kafka-topics --bootstrap-server localhost:9092 --list
  ```
- **Inspect Redis cache keys:**
  ```bash
  docker exec -it payflow-redis redis-cli KEYS "payments::*"
  ```
- **Tear down (keep volumes):**
  ```bash
  docker compose down
  ```
