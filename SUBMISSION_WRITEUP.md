# Blanket Run — Winter Hacks Project Write-Up & Demo Script

## Project Write-Up (Ready for Submission Portal)

### Project Title
**Blanket Run — Winter Donation Dispatch on AWS**

### Tagline
*Warmth, Delivered Safely — Concurrency-safe winter blanket and clothing dispatch built on AWS.*

### The Problem
Every winter across India, student clubs and volunteer groups collect hundreds of blankets, puffer jackets, and thermals for night shelters. In practice, two failure modes break coordination:
1. **Race Conditions (Double-Claiming):** When volunteers browse shared donation stock concurrently, two volunteers claim the exact same bundle, wasting trips and corrupting inventory.
2. **Mid-Route Shelter Changes:** While a volunteer is already en route, a shelter receives supplies from another donor—or experiences a cold-wave surge—making the original route suboptimal or redundant.

### The Solution
**Blanket Run** is a full-stack winter logistics platform built with **React + Vite** and **Java 17 (Amazon Corretto) + Spring Boot 3**, backed by **Amazon DynamoDB**, **Amazon S3**, and **Amazon SNS**:
- **Atomic Optimistic Locking:** Every bundle claim (`POST /api/claims`) and partial split claim (`POST /api/claims/split`) executes a conditional write in DynamoDB (`ConditionExpression: #ver = :expectedVer AND #st = :expectedStatus`). Exactly one volunteer succeeds (`201 Created`); concurrent attempts receive `409 Conflict` with live stock feedback.
- **Geo-Matched Auto-Dispatch & Mid-Route Rerouting:** Computes Haversine distance, urgency weight, and shortage coverage to match bundles to shelters, and automatically flags active runs as `REROUTE_SUGGESTED` with an alternative shelter if needs change mid-route.
- **Mandatory Proof Delivery & Admin Verification:** Enforces JPG/PNG/WEBP/PDF proof upload (`<= 5 MB`) stored in **Amazon S3** before a delivery can transition to `DELIVERED`, followed by Admin verification and an immutable audit ledger exportable as CSV.

### Where AWS Fits
- **Amazon Corretto 17** (`backend/Dockerfile`): Containerized Java 17 runtime for the Spring Boot API.
- **Amazon DynamoDB** (`DynamoInventoryStore.java`, `infra/template.yaml`): Single-table persistence (`BlanketRunData`) with atomic conditional writes preventing duplicate claims.
- **Amazon S3** (`S3ProofStorageService.java`): Secure upload and retrieval of delivery proof images/PDFs.
- **Amazon SNS** (`SnsNotificationService.java`): Real-time notifications (`blanket-run-alerts`) for new donations, claims, mid-route reroutes, deliveries, and admin verification.
- **LocalStack + AWS SAM + AWS Amplify** (`docker-compose.yml`, `infra/template.yaml`, `amplify.yml`): Reproducible local AWS emulation and cloud deployment templates.

---

## Demo Video Script (Under 3 Minutes — Record With Screen + Mic)

* **0:00 – 0:20 | Introduction & Winter Problem**
  * *Screen:* Show the `"Warmth, Delivered."` hero section at `http://localhost:5173/`.
  * *Narration:* "Hi, I’m Vishal More from Team Deva. During winter cold waves, volunteer drives collect blankets and jackets for night shelters—but two volunteers often claim the same bundle at once, or a shelter’s needs change while someone is already on the road. Blanket Run solves both."

* **0:20 – 0:45 | Users & Live Inventory**
  * *Screen:* Scroll smoothly across **Available Bundles**, **Top Responders**, and **Night Shelters**.
  * *Narration:* "Coordinators log winter bundles at collection hubs, shelters publish their required blankets and urgency levels with live shortage math, and volunteers register availability and pick up deliveries."

* **0:45 – 1:35 | Full End-to-End Workflow (Claim → Transit → Mid-Route Reroute → Proof Delivery → Admin Verify)**
  * *Screen:* Click `+ Log Bundle` (or claim an `AVAILABLE` bundle), enter volunteer name, confirm pickup. Click `Start Pickup` in `Active Runs`. Click `Yamuna Night Shelter #4` → `Simulate Reduced Need` (or `Sarai Kale Khan` → `Simulate Reduced Need`). Show the amber **Mid-Route Alert** and click `Reroute`. Select a proof `.png`/`.jpg` file, click `Mark Delivered (Proof Required)`, and click `Admin Verify Delivery`.
  * *Narration:* "Watch the full flow: I claim a bundle, start transit, and when a shelter updates its needs mid-route, Blanket Run detects the delta, flags the run, and lets the volunteer reroute in one click. To finish delivery, proof upload is mandatory, and the admin verifies it while shelter shortages update automatically."

* **1:35 – 2:15 | Live AWS Proof & Concurrency Lock Test**
  * *Screen:* Scroll to `5-Volunteer Lock Test` → click `Run 5-Volunteer Lock Test`. Show 1 `HTTP 201` winner and 4 `HTTP 409` rejected attempts. Switch to `Audit` tab & click `Export CSV`, then briefly show terminal/Docker LocalStack (`aws` profile: DynamoDB `BlanketRunData`, S3 `blanket-run-proofs`, SNS `blanket-run-alerts`).
  * *Narration:* "Here’s the hard part under load: firing 5 concurrent claim threads against the same bundle lets exactly 1 volunteer win and blocks 4 duplicates with HTTP 409 using DynamoDB conditional writes. Every action is logged in the audit trail, proofs are stored in S3, and alerts publish to SNS—running on Amazon Corretto 17 and LocalStack."

* **2:15 – 2:45 | Impact & Close**
  * *Screen:* Open `Admin` tab showing live totals and zone inventory.
  * *Narration:* "Blanket Run keeps winter stock accurate, eliminates wasted volunteer trips, and runs cleanly on AWS Free Tier services. Thank you!"
