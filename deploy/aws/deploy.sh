#!/usr/bin/env bash
# Builds both projects, uploads the images and starts the new version. A version that does not start is rolled back.
# Run the tests first: mvn verify here, npm test in zoheret-web.
source "$(dirname "$0")/common.sh"

TAG=$(date +%Y%m%d-%H%M); REGISTRY=$ACCOUNT.dkr.ecr.us-east-1.amazonaws.com
aws ecr get-login-password | docker login --username AWS --password-stdin "$REGISTRY" >/dev/null
for r in api web; do
  docker build -q --platform linux/amd64 --provenance=false -t "$REGISTRY/mnjlabs/$APP-$r:$TAG" "../../../zoheret-$r"
  docker push -q "$REGISTRY/mnjlabs/$APP-$r:$TAG"
done
python task.py "$ACCOUNT" "$TAG" $(aws secretsmanager list-secrets --filters Key=name,Values=$APP/ --query 'SecretList[].ARN' --output text)
REV=$(aws ecs register-task-definition --cli-input-json file://task.json --query taskDefinition.taskDefinitionArn --output text); rm task.json
if [ "$(aws ecs describe-services --cluster $CLUSTER --services $APP --query "length(services[?status=='ACTIVE'])" --output text)" = 0 ]; then
  TG=$(aws elbv2 describe-target-groups --names $APP-tg --query 'TargetGroups[0].TargetGroupArn' --output text)
  aws ecs create-service --cluster $CLUSTER --service-name $APP --task-definition "$REV" --desired-count 1 --launch-type FARGATE \
    --network-configuration "$NETWORK" --load-balancers "targetGroupArn=$TG,containerName=web,containerPort=8080" --health-check-grace-period-seconds 300 \
    --deployment-configuration 'deploymentCircuitBreaker={enable=true,rollback=true},maximumPercent=200,minimumHealthyPercent=100' --query service.status --output text
else
  aws ecs update-service --cluster $CLUSTER --service $APP --task-definition "$REV" --query 'service.deployments[0].rolloutState' --output text
fi
aws ecs wait services-stable --cluster $CLUSTER --services $APP
RUNNING=$(aws ecs describe-services --cluster $CLUSTER --services $APP --query 'services[0].taskDefinition' --output text)
[ "$RUNNING" = "$REV" ] || { echo "FAILED: rolled back to $RUNNING"; exit 1; }
echo "running: $TAG at https://$DOMAIN"
