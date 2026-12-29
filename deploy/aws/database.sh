#!/usr/bin/env bash
# database.sh create      creates the database "zoheret" and its user on the shared server; other databases are not touched
# database.sh load FILE   runs an SQL file in it, in one transaction
source "$(dirname "$0")/common.sh"

run() {
  aws ecs register-task-definition --cli-input-json file://job.json --query taskDefinition.revision --output text >/dev/null; rm -f job.json job.sql.sh
  TASK=$(aws ecs run-task --cluster $CLUSTER --launch-type FARGATE --task-definition $APP-db --network-configuration "$NETWORK" --query 'tasks[0].taskArn' --output text)
  aws ecs wait tasks-stopped --cluster $CLUSTER --tasks "$TASK"
  aws logs get-log-events --log-group-name /ecs/$APP --log-stream-name "db/db/${TASK##*/}" --query 'events[].message' --output text | tr '\t' '\n' || true
  CODE=$(aws ecs describe-tasks --cluster $CLUSTER --tasks "$TASK" --query 'tasks[0].containers[0].exitCode' --output text)
  echo "exit: $CODE"; [ "$CODE" = 0 ]
}
case "${1:-}" in
create)
  # The administrator password of the shared server is readable for this one job only
  JOB_ROLE=$APP-db-create-role
  cleanup() { rm -f job.json job.sql.sh; aws iam delete-role-policy --role-name $JOB_ROLE --policy-name secrets-read || true
    aws iam detach-role-policy --role-name $JOB_ROLE --policy-arn arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy || true
    aws iam delete-role --role-name $JOB_ROLE || true; }
  trap cleanup EXIT
  ADMIN=$(aws secretsmanager describe-secret --secret-id bearing/db-password --query ARN --output text)
  aws iam create-role --role-name $JOB_ROLE --assume-role-policy-document \
    '{"Version":"2012-10-17","Statement":[{"Effect":"Allow","Principal":{"Service":"ecs-tasks.amazonaws.com"},"Action":"sts:AssumeRole","Condition":{"StringEquals":{"aws:SourceAccount":"'$ACCOUNT'"}}}]}' >/dev/null
  aws iam attach-role-policy --role-name $JOB_ROLE --policy-arn arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy
  aws iam put-role-policy --role-name $JOB_ROLE --policy-name secrets-read --policy-document \
    '{"Version":"2012-10-17","Statement":[{"Effect":"Allow","Action":"secretsmanager:GetSecretValue","Resource":["'$SECRETS:$APP'/db-password-*","'$ADMIN'"]}]}'
  sleep 15
  cat > job.sql.sh <<'JOB'
set -e
PGPASSWORD="$ADMIN_PW" psql -q -v ON_ERROR_STOP=1 -v pw="$APP_PW" -U bearing -d bearing <<'SQL'
SELECT format('CREATE ROLE zoheret LOGIN PASSWORD %L', :'pw') WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'zoheret') \gexec
SELECT format('ALTER ROLE zoheret LOGIN PASSWORD %L CONNECTION LIMIT 8', :'pw') \gexec
GRANT zoheret TO bearing;
SELECT 'CREATE DATABASE zoheret OWNER zoheret' WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'zoheret') \gexec
REVOKE ALL ON DATABASE zoheret FROM PUBLIC;
SELECT 'connections ' || count(*) || ' of ' || current_setting('max_connections') FROM pg_stat_activity;
SQL
PGPASSWORD="$APP_PW" psql -At -v ON_ERROR_STOP=1 -U zoheret -d zoheret -c "select 'database ready: ' || current_database()"
JOB
  python job.py "$ACCOUNT" $JOB_ROLE job.sql.sh "ADMIN_PW=${ADMIN##*:secret:}" "APP_PW=$APP/db-password"
  run ;;
load)
  { echo "set -e"; echo "PGPASSWORD=\"\$APP_PW\" psql -q --single-transaction -v ON_ERROR_STOP=1 -U zoheret -d zoheret > /dev/null <<'END_OF_SQL'"; cat "$2"; echo; echo "END_OF_SQL"
    echo "PGPASSWORD=\"\$APP_PW\" psql -At -U zoheret -d zoheret -c \"select role || ': ' || count(*) from app_user group by role\""; } > job.sql.sh
  python job.py "$ACCOUNT" $APP-exec-role job.sql.sh "APP_PW=$APP/db-password"
  run ;;
*) echo "usage: database.sh create | load FILE"; exit 2 ;;
esac
