# Blanket Run

**Warmth, Delivered Safely — Concurrency-Safe Winter Donation Dispatch on AWS**

Built for **Winter Hacks 2026 — Bharat Builds Tour by WeMakeDevs (AWS Builder Center)**.

---

## 1. Problem Statement
During winter cold waves, volunteer groups collect blankets, jackets, and thermals at community hubs to deliver to night shelters—but coordination breaks down in two critical ways:
1. **Duplicate Claims (Race Conditions):** Two volunteers claim the same donation bundle simultaneously, causing wasted trips and negative/corrupted inventory.
2. **Changing Shelter Needs Mid-Route:** A shelter receives supplies from another donor or experiences a sudden cold-wave surge while a volunteer is already on the road, leaving deliveries misdirected.

## 2. Target Users
- **Donors & Hub Coordinators:** Log incoming winter clothing bundles, edit quantities, or cancel unclaimed stock.
- **Night Shelters:** Track blanket/jacket stock, publish urgency levels (`CRITICAL`, `HIGH`, `NORMAL`), and update needs mid-route.
- **Volunteers:** Register availability, claim full or split bundles, update delivery status (`CLAIMED` → `IN_TRANSIT` → `DELIVERED`), and upload delivery proof.
- **Administrators:** Verify delivery proofs, monitor zone shortages, and audit every inventory & concurrency event.

## 3. Solution
Blanket Run coordinates the entire lifecycle from donation logging to admin-verified delivery using **atomic optimistic version locking** (SQL conditional updates locally and DynamoDB `ConditionExpression` in `aws` mode), **Haversine geo-matching**, **mid-route reroute detection**, **mandatory proof validation**, and an **immutable stock audit ledger**.

---

## 4. Main Features
- **Donation Bundles CRUD & Filtering:** Create, edit, cancel (`CANCELLED`), view, search, and filter bundles (`Available Only`, `In Progress`, `Delivered`, `All`) — delivered/cancelled bundles never appear under Available Bundles.
- **Atomic Full & Split Claiming:** Prevents duplicate claims with optimistic locking (`HTTP 409 Conflict` on stale versions) and supports splitting partial blanket/jacket quantities while keeping remaining items `AVAILABLE`.
- **Night Shelters & Shortage Tracking:** Add shelters, update requirements, and compute exact shortages (`Required - Fulfilled = Remaining`).
- **Mid-Route Rebalance & Rerouting:** Automatically flags active runs as `REROUTE_SUGGESTED` with an alternative shelter match when target shelter needs drop or another shelter turns `CRITICAL`.
- **Volunteer Dashboard:** Register volunteers, toggle `AVAILABLE / BUSY / OFFLINE`, and view delivery history & quantities moved.
- **Mandatory Proof Delivery & Admin Verification:** Enforces JPG/PNG/WEBP/PDF proof upload (`<= 5 MB`) before `DELIVERED`, with Admin verification (`POST /api/claims/{id}/verify`).
- **5-Volunteer Concurrency Lock Test:** Live backend multi-threaded verification showing 1 winner (`201`) and 4 blocked duplicate claims (`409`).
- **Admin Summary & Audit CSV:** Real backend metrics, zone inventory breakdown, and downloadable CSV ledger (`GET /api/export/audit.csv`).

---

## 5. Screenshots
- UI Design & Live Views: Built in a clean light-theme winter aesthetic (`frontend/public/images/hero-winter.jpg`, `bundle-wool.jpg`, `bundle-jackets.jpg`, `bundle-thermals.jpg`). *(Capture live screenshots from `http://localhost:5173/` before final Devpost/WeMakeDevs submission.)*

---

## 6. Technology Stack
- **Frontend:** React `19.0.0`, Vite `6.0.11`, Custom CSS (`frontend/`)
- **Backend:** Java `17`, Spring Boot `3.3.5` (`Web`, `Validation`, `Data JPA`) (`backend/`)
- **Local Persistence:** File-backed H2 (`./data/blanketrun`) + disk proof storage (`./data/proofs`)
- **AWS Stack (`aws` profile):** Amazon Corretto `17`, Amazon DynamoDB, Amazon S3, Amazon SNS, AWS Amplify (`amplify.yml`), AWS SAM (`infra/template.yaml`), LocalStack (`docker-compose.yml`)

---

## 7. Architecture Diagram

```mermaid
flowchart LR
    User["Donors / Shelters / Volunteers / Admin"] --> UI["React + Vite Frontend\n(AWS Amplify)"]
    UI -->|REST JSON / Multipart| API["Spring Boot 3.3.5 API\n(Amazon Corretto 17)"]
    API -->|aws profile: SigV4 Conditional Writes| DDB["Amazon DynamoDB\n(BlanketRunData)"]
    API -->|aws profile: SigV4 PUT/GET| S3["Amazon S3\n(Delivery Proofs)"]
    API -->|aws profile: SigV4 Publish| SNS["Amazon SNS\n(blanket-run-alerts)"]
    API -->|local profile| H2["H2 File DB + Disk Proofs"]
```

---

## 8. AWS Services & Real Usage
| AWS Service / Tool | Files Implementing It | Real Functionality Provided |
| :--- | :--- | :--- |
| **Amazon Corretto 17** | `backend/Dockerfile`, `backend/pom.xml` | Production OpenJDK 17 container runtime for the Spring Boot backend |
| **Amazon DynamoDB** | `DynamoInventoryStore.java`, `infra/template.yaml` | Single-table (`PK`/`SK`) persistence + `ConditionExpression` atomic lock (`#ver = :expectedVer AND #st = :expectedStatus`) |
| **Amazon S3** | `S3ProofStorageService.java`, `ProofStorageService.java` | Validated delivery proof upload/retrieval (`<= 5 MB`, JPG/PNG/WEBP/PDF) |
| **Amazon SNS** | `SnsNotificationService.java` | Publishes real `CreateTopic` + `Publish` alerts for bundle creation, claims, transit, shelter updates, and verification |
| **AWS Amplify** | `amplify.yml` | Frontend build specification for hosting `frontend/dist` |
| **LocalStack + AWS SAM** | `docker-compose.yml`, `infra/localstack-init.sh`, `infra/template.yaml` | Local AWS emulation and repeatable CloudFormation/SAM provisioning |

---

## 9. Environment Variables
Copy `.env.example` to `.env` before running in `aws` mode (never commit `.env`):
- `SPRING_PROFILES_ACTIVE`: `local` (default) or `aws`
- `PORT`: Backend HTTP port (default `8080`)
- `CORS_ALLOWED_ORIGINS`: Allowed frontend origins (default `http://localhost:5173,http://localhost:4173,http://127.0.0.1:5173`)
- `APP_PROOF_DIR`: Local proof storage folder (default `./data/proofs`)
- `AWS_REGION`: AWS region (default `ap-south-1`)
- `AWS_ENDPOINT`: `http://localhost:4566` for LocalStack, or empty for real AWS Cloud
- `AWS_ACCESS_KEY_ID` / `AWS_SECRET_ACCESS_KEY` / `AWS_SESSION_TOKEN`: AWS credentials (required when `SPRING_PROFILES_ACTIVE=aws` and `AWS_ENDPOINT` is blank)
- `APP_DYNAMO_TABLE`, `APP_S3_BUCKET`, `APP_SNS_TOPIC`: AWS resource names

---

## 10. Setup & Run Locally

### Backend Setup (`backend/`)
Requires Java 17+ and Maven 3.9+:
```powershell
cd backend
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-17'
mvn spring-boot:run
```

### Frontend Setup (`frontend/`)
Requires Node.js 20+:
```powershell
cd frontend
npm install
npm run dev
```
Open **http://localhost:5173/** (API runs on **http://localhost:8080/api/dashboard**).

### Database Setup
- **`local` profile:** Automatically creates and persists `./data/blanketrun` (H2 file DB) and `./data/proofs`.
- **`aws` profile (LocalStack):** Start Docker Desktop and run `docker compose up --build` (runs `infra/localstack-init.sh` + Corretto 17 backend).

---

## 11. How to Run Tests
```powershell
# Backend unit, concurrency, AWS adapter, and E2E integration tests (9 tests)
cd backend
mvn test

# Frontend automated tests (3 tests) and production build
cd ..\frontend
npm test
npm run build
```

---

## 12. AWS Deployment Instructions
1. Provision DynamoDB, S3, and SNS using AWS SAM:
   ```powershell
   cd infra
   sam deploy --guided
   ```
2. Build and run the backend container (`backend/Dockerfile` with `amazoncorretto:17-alpine`) on Amazon EC2, App Runner, or ECS Fargate with `SPRING_PROFILES_ACTIVE=aws` and an IAM role granting least-privilege permissions (`dynamodb:*Item`, `dynamodb:Query`, `dynamodb:DescribeTable`, `s3:PutObject`, `s3:GetObject`, `s3:HeadBucket`, `sns:Publish`, `sns:CreateTopic`) scoped to those specific ARNs.
3. Deploy `frontend/` via **AWS Amplify Hosting** using `amplify.yml` with `VITE_API_BASE` set to your backend HTTPS URL.
4. **Cost Safety:** DynamoDB (`PAY_PER_REQUEST`), S3, SNS, and Amplify Free Tier incur minimal/zero cost at hackathon scale; run `sam delete` and delete Amplify/EC2 resources after judging to avoid ongoing charges.

---

## 13. Known Limitations
- **Local vs Live AWS:** Live AWS Cloud / LocalStack connectivity requires active AWS credentials or a running Docker daemon. Without credentials, the app runs persistently using local H2 file storage and disk proof storage.
- **Role Auth:** Volunteer & Admin views are currently open coordinator workflows without Cognito/JWT login gating (ideal next step for production).

## 14. Future Improvements
- Add **Amazon Cognito** authentication for Donor, Volunteer, and Admin roles.
- Add **Amazon SES / SMS** subscriptions on SNS for live volunteer phone notifications.
- Add live GPS route tracking on AWS Location Service.

---

## 15. Team Information
- **Team:** Deva (`6CG795`)
- **Builder:** Vishal More (`@vishal_more`)
- **Event:** Winter Hacks — Bharat Builds Tour (WeMakeDevs × AWS Builder Center)
