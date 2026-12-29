"""Writes job.json: a one-time task that runs a shell script next to the database."""
import json
import sys

account, role, script, *secrets = sys.argv[1:]
prefix = f'arn:aws:secretsmanager:us-east-1:{account}:secret:'
json.dump({
    'family': 'zoheret-db', 'networkMode': 'awsvpc', 'requiresCompatibilities': ['FARGATE'], 'cpu': '256', 'memory': '512',
    'executionRoleArn': f'arn:aws:iam::{account}:role/{role}',
    'containerDefinitions': [{
        'name': 'db', 'image': 'public.ecr.aws/docker/library/postgres:18-alpine', 'essential': True,
        'entryPoint': ['sh', '-c'], 'command': [open(script, encoding='utf-8').read()],
        'environment': [{'name': 'PGHOST', 'value': 'bearing-pg.ccn2momooqg6.us-east-1.rds.amazonaws.com'}, {'name': 'PGSSLMODE', 'value': 'require'}],
        'secrets': [{'name': n, 'valueFrom': prefix + v} for n, v in (s.split('=', 1) for s in secrets)],
        'logConfiguration': {'logDriver': 'awslogs', 'options': {'awslogs-group': '/ecs/zoheret', 'awslogs-region': 'us-east-1', 'awslogs-stream-prefix': 'db'}},
    }],
}, open('job.json', 'w'))  # ASCII escapes: the AWS CLI on Windows cannot read UTF-8 files
