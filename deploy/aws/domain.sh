#!/usr/bin/env bash
# Run once after the DNS records exist: attaches the certificate to the load balancer.
source "$(dirname "$0")/common.sh"

CERT=$(aws acm list-certificates --certificate-statuses ISSUED --query "CertificateSummaryList[?DomainName=='$DOMAIN'].CertificateArn|[0]" --output text)
[ "$CERT" != None ] || { echo "certificate: not issued yet, a DNS record is missing or not visible yet"; exit 1; }
aws elbv2 add-listener-certificates --certificates CertificateArn="$CERT" --listener-arn "$(listener 443)" >/dev/null
echo "certificate attached: https://$DOMAIN"
