"""Writes task.json: the website (nginx) and the API in one task, so they talk over localhost."""
import json
import sys

account, tag, *arns = sys.argv[1:]
# Full addresses only: AWS mistakes a name such as jwt-secret (dash and six letters) for one with its own random ending
arn_of = {a.split(':secret:zoheret/')[1][:-7]: a for a in arns}
image = f'{account}.dkr.ecr.us-east-1.amazonaws.com/mnjlabs/zoheret-'


def pairs(values):
    return [{'name': k, 'value': v} for k, v in values.items()]


def secrets(values):
    return [{'name': k, 'valueFrom': arn_of[v]} for k, v in values.items()]


def container(name, port, memory, check, **more):
    return {'name': name, 'image': f'{image}{name}:{tag}', 'essential': True, 'memory': memory, 'portMappings': [{'containerPort': port}],
            'healthCheck': {'command': ['CMD-SHELL', check], 'interval': 30, 'timeout': 5, 'retries': 3, 'startPeriod': 180},
            'logConfiguration': {'logDriver': 'awslogs', 'options': {'awslogs-group': '/ecs/zoheret', 'awslogs-region': 'us-east-1', 'awslogs-stream-prefix': name}}, **more}


json.dump({
    'family': 'zoheret', 'networkMode': 'awsvpc', 'requiresCompatibilities': ['FARGATE'], 'cpu': '512', 'memory': '1024',
    'runtimePlatform': {'cpuArchitecture': 'X86_64', 'operatingSystemFamily': 'LINUX'},
    'executionRoleArn': f'arn:aws:iam::{account}:role/zoheret-exec-role',
    'containerDefinitions': [
        container('api', 8090, 900, 'wget -qO- http://127.0.0.1:8090/actuator/health || exit 1',
                  environment=pairs({
                      'DB_URL': 'jdbc:postgresql://bearing-pg.ccn2momooqg6.us-east-1.rds.amazonaws.com:5432/zoheret?sslmode=require',
                      # The shared database server allows few connections
                      'SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE': '3', 'SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE': '1',
                      'JAVA_TOOL_OPTIONS': '-Xmx480m',
                      'VAPID_SUBJECT': 'https://orderaclean.mnjlabs.com',
                      # Codes appear on the screen: keep SITE_PASSWORD until this is "micropay"
                      'SMS_PROVIDER': 'test'}),
                  secrets=secrets({'DB_PASSWORD': 'db-password', 'JWT_SECRET': 'jwt-secret', 'VAPID_PUBLIC_KEY': 'vapid-public', 'VAPID_PRIVATE_KEY': 'vapid-private'})),
        container('web', 8080, 100, 'wget -qO- http://127.0.0.1:8080/healthz || exit 1',
                  dependsOn=[{'containerName': 'api', 'condition': 'HEALTHY'}],
                  environment=pairs({'API_UPSTREAM': 'http://127.0.0.1:8090'}), secrets=secrets({'SITE_PASSWORD': 'site-password'})),
    ],
}, open('task.json', 'w'))
