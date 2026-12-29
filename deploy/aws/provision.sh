#!/usr/bin/env bash
# Creates the AWS resources of Order a Clean. Safe to run again: existing resources are kept.
# Shared with the other apps and not changed: cluster "mnjlabs", load balancer "mnjlabs-alb", database server "bearing-pg".
source "$(dirname "$0")/common.sh"

for r in api web; do
  aws ecr describe-repositories --repository-names mnjlabs/$APP-$r >/dev/null 2>&1 \
    || aws ecr create-repository --repository-name mnjlabs/$APP-$r --image-scanning-configuration scanOnPush=true >/dev/null
done
aws logs create-log-group --log-group-name /ecs/$APP 2>/dev/null || true
aws logs put-retention-policy --log-group-name /ecs/$APP --retention-in-days 30

secret() { aws secretsmanager describe-secret --secret-id "$APP/$1" >/dev/null 2>&1 \
  || aws secretsmanager create-secret --name "$APP/$1" --secret-string "$2" >/dev/null; }
secret db-password "$(openssl rand -hex 20)"
secret jwt-secret "$(openssl rand -hex 32)"
# Easy to type, without letters that look alike
secret site-password "$(python -c "import secrets; print('-'.join(''.join(secrets.choice('abcdefghjkmnpqrstuvwxyz23456789') for _ in range(4)) for _ in range(3)))" | tr -d '\r')"
if ! aws secretsmanager describe-secret --secret-id $APP/vapid-private >/dev/null 2>&1; then
  read -r PUB PRIV < <(node -e "const e=require('crypto').createECDH('prime256v1');e.generateKeys();const k=e.getPrivateKey();const p=Buffer.concat([Buffer.alloc(32-k.length),k]);console.log(e.getPublicKey('base64url')+' '+p.toString('base64url'))")
  secret vapid-public "$PUB"; secret vapid-private "$PRIV"
fi
echo "ok: image stores, logs, secrets"

ROLE=$APP-exec-role
aws iam get-role --role-name $ROLE >/dev/null 2>&1 || aws iam create-role --role-name $ROLE --assume-role-policy-document \
  '{"Version":"2012-10-17","Statement":[{"Effect":"Allow","Principal":{"Service":"ecs-tasks.amazonaws.com"},"Action":"sts:AssumeRole","Condition":{"StringEquals":{"aws:SourceAccount":"'$ACCOUNT'"}}}]}' >/dev/null
aws iam attach-role-policy --role-name $ROLE --policy-arn arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy
aws iam put-role-policy --role-name $ROLE --policy-name secrets-read --policy-document \
  '{"Version":"2012-10-17","Statement":[{"Effect":"Allow","Action":"secretsmanager:GetSecretValue","Resource":"'$SECRETS:$APP'/*"}]}'
echo "ok: role"

CERT=$(aws acm list-certificates --query "CertificateSummaryList[?DomainName=='$DOMAIN'].CertificateArn|[0]" --output text)
[ "$CERT" != None ] || { CERT=$(aws acm request-certificate --domain-name $DOMAIN --validation-method DNS --query CertificateArn --output text); sleep 10; }
VPC=$(aws elbv2 describe-load-balancers --names mnjlabs-alb --query 'LoadBalancers[0].VpcId' --output text)
TG=$(aws elbv2 describe-target-groups --names $APP-tg --query 'TargetGroups[0].TargetGroupArn' --output text 2>/dev/null) || TG=""
[ -n "$TG" ] || TG=$(aws elbv2 create-target-group --name $APP-tg --protocol HTTP --port 8080 --vpc-id "$VPC" --target-type ip \
  --health-check-path /healthz --healthy-threshold-count 2 --unhealthy-threshold-count 3 --query 'TargetGroups[0].TargetGroupArn' --output text)
aws elbv2 modify-target-group-attributes --target-group-arn "$TG" --attributes Key=deregistration_delay.timeout_seconds,Value=30 >/dev/null
rule() { aws elbv2 describe-rules --listener-arn "$1" --output text | grep -q "$DOMAIN" \
  || aws elbv2 create-rule --listener-arn "$1" --priority 19 --conditions Field=host-header,Values=$DOMAIN --actions "$2" >/dev/null; }
rule "$(listener 443)" "Type=forward,TargetGroupArn=$TG"
rule "$(listener 80)" 'Type=redirect,RedirectConfig={Protocol=HTTPS,Port=443,StatusCode=HTTP_301}'
echo "ok: certificate, load balancer rules"

echo "== DNS records to add at Squarespace (type CNAME)"
host() { echo "${1%.}" | sed 's/\.mnjlabs\.com$//'; }
echo "$(host $DOMAIN)  ->  $(aws elbv2 describe-load-balancers --names mnjlabs-alb --query 'LoadBalancers[0].DNSName' --output text)"
read -r N V < <(aws acm describe-certificate --certificate-arn "$CERT" --query 'Certificate.DomainValidationOptions[0].ResourceRecord.[Name,Value]' --output text)
echo "$(host "$N")  ->  ${V%.}"
