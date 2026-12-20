# Blanket Run — Live LocalStack & Amazon Corretto 17 Verification Evidence

**Verified on:** `2026-12-20`
**Docker Stack (`docker compose up --build -d`):**
- `blanket-run-localstack` (`localstack/localstack:3.8`) — Healthy on port `4566`
- `blanket-run-backend` (`amazoncorretto:17-alpine`, `SPRING_PROFILES_ACTIVE=aws`) — Up on port `8080`
- Frontend (`http://localhost:5173/`) connected live to `:8080`

## 1. Backend Health Check (`GET /api/health`)
```json
{
  "mode": "aws",
  "storageBackend": "Amazon DynamoDB (ConditionalCheckExpression Optimistic Locking)",
  "messagingBackend": "Amazon SNS (blanket-run-alerts)",
  "proofBucketBackend": "Amazon S3 (blanket-run-proofs)",
  "javaRuntime": "Amazon.com Inc. 17.0.21.1"
}
```

## 2. Live LocalStack AWS Resource Verification
- **Amazon DynamoDB (`BlanketRunData`):**
  - `awslocal dynamodb list-tables` → `["BlanketRunData"]`
  - Created bundle `bnd-8a9fff`, claimed and delivered via API, persisted in DynamoDB.
  - Ran 5-volunteer concurrent race test (`POST /api/demo/simulate-race?bundleId=bnd-101&shelterId=sh-yamuna`):
    - **API Result:** `passed=true`, `successCount=1`, `conflictCount=4`, `finalBundleStatus=CLAIMED`
    - **Browser UI Result:** `PASS · Final Status: CLAIMED` (1 × `HTTP 201`, 4 × `HTTP 409`)
- **Amazon S3 (`blanket-run-proofs`):**
  - Uploaded PNG proof via `POST /api/claims/clm-535ce2/deliver`
  - `awslocal s3 ls s3://blanket-run-proofs` → `clm-535ce2-9a572b-blanket_run_proof.png` (`16` bytes)
- **Amazon SNS (`blanket-run-alerts`):**
  - `awslocal sns list-topics` → `arn:aws:sns:us-east-1:000000000000:blanket-run-alerts`
  - Dashboard confirmed `6` live events delivered with `delivered: true` and `transport: "AMAZON_SNS"`.

## 3. Live UI Screenshot (Connected to LocalStack `aws` Backend)
![Admin Dashboard Live on LocalStack DynamoDB](screenshots/admin-live-aws.png)
