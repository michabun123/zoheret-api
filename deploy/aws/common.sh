# Settings shared by the scripts in this folder
set -euo pipefail
export AWS_PAGER="" MSYS_NO_PATHCONV=1 AWS_DEFAULT_REGION=us-east-1
aws() { command aws "$@" | tr -d '\r'; }
cd "$(dirname "$0")"
APP=zoheret; DOMAIN=orderaclean.mnjlabs.com; CLUSTER=mnjlabs
ACCOUNT=$(aws sts get-caller-identity --query Account --output text)
SECRETS=arn:aws:secretsmanager:us-east-1:$ACCOUNT:secret
ALB=$(aws elbv2 describe-load-balancers --names mnjlabs-alb --query 'LoadBalancers[0].LoadBalancerArn' --output text)
listener() { aws elbv2 describe-listeners --load-balancer-arn "$ALB" --query "Listeners[?Port==\`$1\`].ListenerArn|[0]" --output text; }
NETWORK='awsvpcConfiguration={subnets=[subnet-0bc66ed244849c9c7,subnet-03d160f36d82a734c],securityGroups=[sg-0b2b2b4ce14915a21],assignPublicIp=ENABLED}'
