# NeuroDetect

Multilingual ASD and ADHD screening and clinical review platform with caregiver, doctor, and admin portals.

## Architecture

### Frontend (`Frontend/chatbot-web`)
- **Next.js (App Router), React, TypeScript, Tailwind CSS**
- Port `3000`
- Role-based portals for **Caregivers/Parents**, **Doctors**, and **Admins**
- Supports English (`en`), Hindi (`hi`), and Hinglish (`hi-Latn`), including voice input/output

### Backend Microservices (`Backend/services`)
Spring Boot (Java) services backed by isolated PostgreSQL databases and Keycloak OIDC authentication:

| Service | Port | Database | Responsibility |
| :--- | :--- | :--- | :--- |
| `question-bank-service` | `8081` | `questionnaire_db` | Versioned multilingual question bank, options, and admin management |
| `assessment-service` | `8082` | `assessment_db` | Adaptive screening sessions, responses, and preliminary analysis |
| `conversation-service` | `8083` | `conversation_db` | Caregiver chat orchestration and message history |
| `identity-access-service` | `8084` | `identity_db` | User profiles, caregiver/doctor/patient accounts, and audit logs |
| `case-management-service` | `8085` | `case_db` | Clinical case tracking and doctor assignments |
| `report-service` | `8086` | `report_db` | Screening PDF report generation (with Devanagari font support) |
| `clinical-review-service` | `8087` | `clinical_review_db` | Doctor clinical review workflow and report release |
| `notification-service` | `8088` | `notification_db` | Event-driven in-app notifications, SSE delivery, and preferences |
| `messaging-service` | `8089` | `messaging_db` | Secure case-linked doctor–caregiver messaging and outbox events |
| `ai-model-service` | `8090` | `ai_model_db` | Live Ollama Qwen3 inference, thinking traces, dataset ingestion, and fine-tuning registry |
| `voice-service` | `8091` | — | Local Whisper STT (`whisper-cli`) and multilingual TTS (English, Hindi, Hinglish) |

### Infrastructure (`Backend/infrastructure` & `compose.yaml`)
- **PostgreSQL 16** (port `5432`) with multi-database initialization
- **Keycloak** (port `8080`) with preconfigured `neurodetect` realm
- **Ollama** (port `11434`) for local LLM inference

### Model Configuration (`models.env`)
All LLM (Ollama / MLX LoRA), Speech-to-Text (Whisper EN/HI/Hinglish), and Text-to-Speech (EN/HI/Hinglish) model names and local paths live in a single root file: `models.env` (see `models.env.example`). Edit `models.env` and restart `./start.sh` to swap any model without changing code.

## Getting Started

### Prerequisites
- Docker & Docker Compose
- Java 21+
- Node.js 20+
- Python 3.11+

### Setup
1. Copy the environment template and update values as needed:
   ```bash
   cp .env.example .env
   ```
2. Start infrastructure (PostgreSQL, Keycloak, Ollama):
   ```bash
   docker compose up -d
   ```
3. Start all services and the frontend:
   ```bash
   ./start.sh
   ```
4. Stop all services:
   ```bash
   ./stop.sh
   ```

## Testing

- **Frontend unit tests:**
  ```bash
  cd Frontend/chatbot-web
  npm run typecheck
  npm test
  ```
- **Backend service tests:**
  ```bash
  cd Backend/services/<service-name>
  ./mvnw test
  ```
