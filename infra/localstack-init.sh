#!/bin/bash
set -e

echo "Initializing LocalStack AWS resources for Blanket Run..."

awslocal s3 mb s3://blanket-run-proofs || true

awslocal sns create-topic --name blanket-run-alerts || true

awslocal dynamodb create-table \
  --table-name BlanketRunData \
  --attribute-definitions \
    AttributeName=PK,AttributeType=S \
    AttributeName=SK,AttributeType=S \
  --key-schema \
    AttributeName=PK,KeyType=HASH \
    AttributeName=SK,KeyType=RANGE \
  --billing-mode PAY_PER_REQUEST || true

echo "LocalStack AWS resources ready!"
