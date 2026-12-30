# Order a Clean on AWS

Address: https://orderaclean.mnjlabs.com (region us-east-1). It is a **demo**: SMS codes are shown on the screen, so one shared password protects the whole site.

```
browser -> mnjlabs-alb (HTTPS) -> task "zoheret": web (nginx, 8080) -> api (Spring Boot, localhost:8090) -> bearing-pg / database zoheret
```

| Resource | Name |
|---|---|
| Service and task | `zoheret` in ECS cluster `mnjlabs` (shared), Fargate 0.5 vCPU / 1 GB, both containers in one task |
| Images | ECR `mnjlabs/zoheret-api`, `mnjlabs/zoheret-web` |
| Load balancer | shared `mnjlabs-alb`, rule priority 19 on ports 443 and 80, target group `zoheret-tg` |
| Database | database and user `zoheret` on the shared RDS server `bearing-pg` |
| Secrets | `zoheret/db-password`, `jwt-secret`, `vapid-public`, `vapid-private`, `site-password` |
| Role | `zoheret-exec-role`, reads only its own secrets |
| Logs | CloudWatch `/ecs/zoheret`, 30 days |

One task costs about $22 a month (Fargate and its public address). The cluster, load balancer and database server were already there.

## The site password

User name: `demo`. Password: AWS Console, region N. Virginia, Secrets Manager, `zoheret/site-password`, **Retrieve secret value**.
To change it, edit it there (letters, digits and `-` only) and run `deploy.sh`. Everyone is asked again.

## Design decisions

- **One task for both containers**: they talk over localhost, so the API has no public address and Swagger is not reachable from outside.
- **One copy only**: request limits and sign-in attempts are counted in memory. Move them to Redis before running more.
- **Few database connections**: `bearing-pg` allows 79 and 67 were in use on 2026-12-29. The app uses at most 3, or 6 while a new version replaces the old one. Enlarge the server before raising this.

## DNS at Squarespace (domain mnjlabs.com, type CNAME)

| Host | Data |
|---|---|
| `orderaclean` | `mnjlabs-alb-1240948101.us-east-1.elb.amazonaws.com` |
| `_174bb79957758c21cc44448a0d2d42c8.orderaclean` | `_87845fad21d5ba7a28396bd2d53dfb6a.wzccmgtwzk.acm-validations.aws` |

Keep the second record: AWS renews the certificate with it.

## Scripts (Git Bash, AWS CLI signed in)

| Script | What it does |
|---|---|
| `provision.sh` | Creates everything above and prints the DNS records; safe to repeat |
| `database.sh create` | Creates the database and its user, as a one-time task |
| `database.sh load FILE` | Runs an SQL file in the database, in one transaction |
| `deploy.sh` | Builds and uploads both projects and starts the new version; a version that does not start is rolled back |
| `domain.sh` | Once, after the DNS records exist: attaches the certificate |

`common.sh` holds shared settings; `task.py` and `job.py` write the task definitions.

## Opening it to real people

1. Store the Micropay token: AWS Console, Secrets Manager, new secret `zoheret/micropay-token`. Never put it in git or in a chat
2. In `task.py`: `SMS_PROVIDER` = `micropay`, and add `'MICROPAY_TOKEN': 'micropay-token'` to the API's secrets
3. Delete the invented demo people (phones `+9725090000…`), their bookings first; their ratings are invented too
4. Remove `SITE_PASSWORD` from `task.py`, then run `deploy.sh`

## Troubleshooting

| Problem | Solution |
|---|---|
| Certificate warning | `domain.sh` has not run, or the DNS records are missing |
| `domain.sh` says "not issued yet" | Check the long record: Host without `.mnjlabs.com`, no dot at the end. It can take up to an hour |
| 503 | No healthy task: see the `api` stream in `/ecs/zoheret` |
| `too many connections` | The shared database server is full, see above |
