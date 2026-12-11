# FoodBridge

Routes surplus food to people before it spoils, using graph algorithms, SQL and AWS.

[![CI](https://github.com/Prasanjeet0108/fooneedy/actions/workflows/ci.yml/badge.svg)](https://github.com/Prasanjeet0108/fooneedy/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot 4.2](https://img.shields.io/badge/Spring%20Boot-4.2-6DB33F)
![PostgreSQL 16](https://img.shields.io/badge/PostgreSQL-16-336791)
![AWS](https://img.shields.io/badge/AWS-RDS%20%7C%20S3%20%7C%20SNS%20%7C%20Secrets%20Manager%20%7C%20CloudFormation-FF9900)

Restaurants, hotels and caterers often have cooked food left over that they are about to throw away,
while shelters, orphanages and NGOs need meals. FoodBridge decides which batch of food goes to which
recipient so that as many meals as possible arrive before they expire. The matching is provably
optimal: no other plan delivers more meals.

![FoodBridge dashboard](docs/dashboard.png)

## Table of contents

1. [The problem](#1-the-problem)
2. [Why it is hard: the greedy trap](#2-why-it-is-hard-the-greedy-trap)
3. [The solution: min-cost max-flow](#3-the-solution-min-cost-max-flow)
4. [Benchmark results](#4-benchmark-results)
5. [Architecture](#5-architecture)
6. [How each technology is used](#6-how-each-technology-is-used)
7. [Quick start (2 minutes, no setup)](#7-quick-start-2-minutes-no-setup)
8. [API reference](#8-api-reference)
9. [Testing](#9-testing)
10. [Deploying to AWS](#10-deploying-to-aws)
11. [Project structure](#11-project-structure)
12. [Design decisions and limitations](#12-design-decisions-and-limitations)

## 1. The problem

According to the [UNEP Food Waste Index Report 2024](https://www.unep.org/resources/publication/food-waste-index-report-2024),
about 1.05 billion tonnes of food were wasted in 2022, while 783 million people were affected by hunger.
A large share of that waste is cooked food from restaurants, hotels, caterers and weddings that was
still good to eat, but nobody collected it in time.

Matching that food to people over phone calls and WhatsApp does not scale, because every batch comes
with hard constraints:

| Constraint | Example |
|---|---|
| Expiry | Biryani cooked at 7 pm is safe until about midnight, and travel time counts. |
| Diet | A children's home accepts vegetarian food only. |
| Cold chain | Chicken curry must go to a recipient with a refrigerator. |
| Capacity | A shelter can serve at most 120 meals a day, across all donors. |
| Distance | Couriers will not drive 25 km across the city for 10 meals. |

## 2. Why it is hard: the greedy trap

The obvious strategy is what a busy dispatcher would do: take the food that expires first and send it
to the nearest recipient with room. It is fast, but it can waste food that a better plan would save:

```text
  Listing A: 10 meals, expires in 2h, warm      Listing B: 10 meals, expires in 5h, needs a fridge
          │                                              │
          ├── 1 km ──► R1 (fridge, room for 10) ◄── 0 km ┘
          └── 2 km ──► R2 (no fridge, room for 10)

  Greedy:   A is more urgent, R1 is nearer  →  A → R1.  B can only use R1, which is now full.
            Result: 10 meals saved, 10 meals in the bin.
  Optimal:  A → R2, B → R1.   Result: 20 meals saved.
```

This exact scenario is a unit test (`StrategyBehaviourTest.greedyFallsIntoTheTrap`). Real cities
have dozens of donors and recipients, and conflicts like this are hard to spot by hand. In the
benchmark below, greedy saved fewer meals than the optimal plan in 88 of 100 simulated cities with
80 listings and 40 recipients.

## 3. The solution: min-cost max-flow

FoodBridge models the city as a flow network and solves it with min-cost max-flow (successive
shortest augmenting paths, using Dijkstra with Johnson potentials). The solver is written from scratch
in [`MinCostMaxFlow.java`](src/main/java/com/foodbridge/matching/MinCostMaxFlow.java).

```mermaid
flowchart LR
    S((Source)) -- "cap = meals<br/>cost = urgency" --> L1[Listing A]
    S -- "cap = meals<br/>cost = urgency" --> L2[Listing B]
    L1 -- "cap = meals<br/>cost = distance" --> R1[Recipient 1]
    L1 -- "cost = distance" --> R2[Recipient 2]
    L2 -- "cost = distance" --> R1
    R1 -- "cap = capacity left today" --> T((Sink))
    R2 -- "cap = capacity left today" --> T
```

* An edge from a listing to a recipient exists only if the delivery is feasible: the diet matches,
  cold food goes to a fridge, the distance is at most 15 km, and `now + travel time + 30 min safety margin ≤ expiry`.
  [`MatchingProblem`](src/main/java/com/foodbridge/matching/MatchingProblem.java) works out feasibility
  once, so every strategy is compared on the same graph.
* The max flow is the largest number of meals that can be delivered safely. That is the main goal,
  and no greedy ordering can beat it.
* The min cost breaks ties among the maximum solutions. It prefers food that expires sooner (urgency
  cost) and shorter trips (distance cost per meal).
* Large batches, such as a 120-meal wedding buffet, are split across several recipients automatically.

Complexity is O(A · E log V) for A augmenting paths. [docs/ALGORITHM.md](docs/ALGORITHM.md) has a
longer walk-through with a worked example and the correctness argument.

## 4. Benchmark results

Both strategies ran on the same 100 random synthetic cities for each size (Bengaluru-sized, 12 km
radius, mixed veg and non-veg, 25% cold food, shelf life from 45 min to 8 h). You can run the same
comparison on any city with `GET /api/matching/simulate?listings=80&recipients=40&seed=1`, changing
the sizes and the seed.

| City size (listings × recipients) | Meals saved: greedy | Meals saved: min-cost flow | Min-cost flow better / tie / worse | Extra meals per city (avg) | km per meal: greedy → min-cost flow | Min-cost flow solve time (median) |
|---|---|---|---|---|---|---|
| 40 × 20  | 87.5% | **93.3%** | 87 / 13 / **0** | +98  | 4.85 → **4.48** | 1 ms |
| 80 × 40  | 89.7% | **94.1%** | 88 / 12 / **0** | +149 | 3.92 → **3.35** | 5 ms |
| 200 × 100 | 94.3% | **97.3%** | 92 / 8 / **0** | +257 | 2.83 → **2.24** | 68 ms |
| 400 × 200 | 95.4% | **97.9%** | 96 / 4 / **0** | +419 | 2.14 → **1.58** | 0.7 s |

* Min-cost flow never saved fewer meals than greedy in any of the 400 cities, which is what the
  theory predicts.
* It also drives 8 to 26% fewer kilometres per meal.
* Greedy is faster (under 1 ms). The matching job runs every 5 minutes on tens of listings, though,
  and at that size the optimal solver takes milliseconds. The largest city the simulator allows
  (1,000 × 300, about 160,000 feasible routes) takes about 2.4 s.

*(Percentages are of all meals posted, including food that no recipient could reach in time.)*

## 5. Architecture

```mermaid
flowchart LR
    D["Donor app / dashboard"]
    N["NGO / shelter"]
    subgraph AWS["AWS (all created by CloudFormation)"]
        EB["Elastic Beanstalk<br/>Spring Boot 4 · Java 21"]
        RDS[("RDS PostgreSQL 16")]
        S3[("S3<br/>food photos")]
        SNS["SNS topic<br/>allocation events"]
        SM["Secrets Manager<br/>DB credentials"]
    end
    D -- "REST API" --> EB
    D -- "presigned PUT" --> S3
    EB -- "JDBC + Flyway" --> RDS
    EB -- "read at startup" --> SM
    EB -- "publish" --> SNS
    SNS -- "email / SMS,<br/>filtered per recipient" --> N
```

The matching job ([`MatchingService`](src/main/java/com/foodbridge/service/MatchingService.java)) runs every 5 minutes:

1. Take a database lease, so only one server matches at a time, even when the app is scaled out.
2. Mark food whose time is up as `EXPIRED`.
3. Load the open listings and the recipients that still have capacity today (one SQL query with a derived table).
4. Solve. This step is pure Java with no I/O, and it is fully unit-tested.
5. In one transaction, record the run, decrement each listing with optimistic locking and insert the
   allocations. If anything changed underneath, the whole run rolls back and is retried on the next cycle.
6. After the commit, publish one SNS message per allocation, so a notification failure never undoes saved food.

An allocation goes `PENDING → PICKED_UP → DELIVERED`, or `PENDING → CANCELLED`. Cancelled meals go
back to the listing, and the next run routes them again.

## 6. How each technology is used

### Java 21

* The algorithms are written from scratch: min-cost max-flow, the greedy EDF baseline, haversine
  distances and a reproducible city generator.
* Matching uses the strategy pattern. A new algorithm only has to implement `MatchingStrategy` to show
  up in the API and the benchmark.
* It uses modern Java features: records, text blocks, `SplittableRandom` and virtual threads.
* Spring Boot 4.2 provides REST with Bean Validation, RFC 9457 problem-detail errors, scheduling,
  Actuator health probes and OpenAPI/Swagger UI.

### SQL (PostgreSQL 16)

There is no ORM. Every query is written by hand with Spring's `JdbcClient`, so the SQL is easy to see and review.

| Technique | Where |
|---|---|
| Schema versioning with Flyway migrations | [`db/migration`](src/main/resources/db/migration) |
| Integrity rules in the database (`CHECK`, `FOREIGN KEY`, `UNIQUE`), for example `remaining_meals BETWEEN 0 AND quantity_meals` | `V1__core_schema.sql` |
| Indexes for the hot queries, for example `(status, expires_at)` for open listings | `V1__core_schema.sql` |
| Optimistic locking with a `version` column in a conditional `UPDATE` | `FoodListingRepository.consumeMeals` |
| A distributed lease (a single-row conditional `UPDATE`, like ShedLock) | `MatchingLockRepository` |
| Atomic state transitions (`WHERE status = 'PENDING'`) | `AllocationRepository` |
| Views for reporting | `V2__analytics_views.sql` |
| CTEs, window functions (`RANK()`, running `SUM() OVER`, 7-day moving `AVG() OVER`), `AT TIME ZONE` and conditional aggregation | `AnalyticsRepository` |

Here is the donor leaderboard query as an example:

```sql
WITH donor_totals AS (
    SELECT d.id, d.name, d.donor_type,
           COUNT(o.listing_id)                 AS listings,
           COALESCE(SUM(o.meals_allocated), 0) AS meals_rescued,
           COALESCE(SUM(o.meals_wasted), 0)    AS meals_wasted
    FROM donor d
    LEFT JOIN v_listing_outcome o ON o.donor_id = d.id
    GROUP BY d.id, d.name, d.donor_type
)
SELECT RANK() OVER (ORDER BY meals_rescued DESC) AS leaderboard_rank,
       id, name, donor_type, listings, meals_rescued, meals_wasted,
       ROUND(100.0 * meals_rescued / NULLIF(meals_rescued + meals_wasted, 0), 1) AS rescue_rate_pct
FROM donor_totals
ORDER BY leaderboard_rank, name
LIMIT :limit
```

```mermaid
erDiagram
    DONOR ||--o{ FOOD_LISTING : posts
    FOOD_LISTING ||--o{ ALLOCATION : "is split into"
    RECIPIENT ||--o{ ALLOCATION : receives
    MATCHING_RUN ||--o{ ALLOCATION : creates
    DONOR {
        bigint id PK
        varchar donor_type
        float latitude
        float longitude
    }
    FOOD_LISTING {
        bigint id PK
        bigint donor_id FK
        varchar diet_type
        int quantity_meals
        int remaining_meals
        bool requires_refrigeration
        timestamptz expires_at
        varchar status
        int version
    }
    RECIPIENT {
        bigint id PK
        int daily_capacity
        bool accepts_veg
        bool accepts_non_veg
        bool has_refrigeration
    }
    ALLOCATION {
        bigint id PK
        bigint listing_id FK
        bigint recipient_id FK
        bigint matching_run_id FK
        int meals
        numeric distance_km
        varchar status
    }
    MATCHING_RUN {
        bigint id PK
        varchar strategy
        int meals_available
        int meals_allocated
    }
```

The same migrations run on H2 in PostgreSQL mode, so local runs need no setup, and CI runs the full
test suite against a real PostgreSQL 16 to check that the SQL is portable.

### AWS

| Service | What FoodBridge uses it for |
|---|---|
| RDS for PostgreSQL | The production database: encrypted, private, with automated backups |
| S3 | Food photos. Clients upload straight to S3 with presigned PUT URLs, so images never pass through the app servers. The bucket is private and TLS-only, and a lifecycle rule deletes photos after 30 days |
| SNS | Allocation alerts. Each message carries a `recipientId` attribute, so every NGO's email or SMS subscription can use a filter policy to receive only its own food |
| Secrets Manager | AWS generates the database password and the app reads it at startup. The password is not in the code, the config or any environment variable |
| IAM | A least-privilege instance role: only `s3:PutObject/GetObject` on `listings/*`, `sns:Publish` on one topic and `secretsmanager:GetSecretValue` on one secret. There are no access keys anywhere |
| CloudFormation | All of the above as code in [`infra/foodbridge-stack.yml`](infra/foodbridge-stack.yml), which CI checks with `cfn-lint` |
| Elastic Beanstalk | Runs the Spring Boot jar on Amazon Corretto 21, with CloudWatch logs and health checks |

Every AWS integration has a local stand-in: disk storage instead of S3, and log lines instead of SNS.
The `foodbridge.aws.enabled` setting picks between them, so the project runs on any laptop without an
AWS account.

## 7. Quick start (2 minutes, no setup)

You only need Java 21. The Maven wrapper downloads Maven for you.

```bash
git clone https://github.com/Prasanjeet0108/fooneedy.git
```

```bash
cd FoodBridge
```

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=demo
```

Then open:

* the dashboard at http://localhost:8080, and click Run matching now
* Swagger UI at http://localhost:8080/swagger-ui.html
* the health check at http://localhost:8080/actuator/health

The `demo` profile loads 7 fictional donors and 7 recipients in Bengaluru, replays a week of history
through the real matching engine so the charts have data, and posts fresh food for today.

To run it with PostgreSQL instead (needs Docker):

```bash
docker compose up --build
```

To try the API with curl:

```bash
curl -s -X POST localhost:8080/api/matching/run
```

```bash
curl -s "localhost:8080/api/matching/simulate?listings=80&recipients=40&seed=1"
```

```bash
curl -s -X POST localhost:8080/api/listings -H 'Content-Type: application/json' \
  -d '{"donorId":1,"title":"Veg pulao","dietType":"VEG","quantityMeals":30,"shelfLifeMinutes":240}'
```

## 8. API reference

Full interactive docs are at `/swagger-ui.html`. Errors use [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) problem details.

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/donors` | Register a donor |
| `GET` | `/api/donors`, `/api/donors/{id}` | List / get donors |
| `POST` | `/api/recipients` | Register a recipient (capacity, diet, fridge) |
| `GET` | `/api/recipients/{id}/allocations` | A recipient's inbox |
| `POST` | `/api/recipients/{id}/pause` · `/resume` | Stop / restart receiving food |
| `POST` | `/api/listings` | Post surplus food (`shelfLifeMinutes` or `expiresAt`) |
| `GET` | `/api/listings?status=AVAILABLE` | Browse listings |
| `POST` | `/api/listings/{id}/photo` | Get a presigned URL to upload a photo |
| `POST` | `/api/listings/{id}/cancel` | Withdraw a listing |
| `POST` | `/api/matching/run?strategy=MIN_COST_FLOW` | Run the engine now (it also runs every 5 min in prod) |
| `GET` | `/api/matching/simulate?listings=&recipients=&seed=` | Benchmark all strategies on a synthetic city (read-only) |
| `POST` | `/api/allocations/{id}/pickup` · `/deliver` · `/cancel` | Move an allocation through its lifecycle |
| `GET` | `/api/analytics/impact` | Meals rescued, rescue rate, food and CO₂e saved |
| `GET` | `/api/analytics/leaderboard` · `/daily` · `/recipient-load` · `/waste-by-hour` · `/strategies` | Reports |

## 9. Testing

```bash
./mvnw verify
```

There are 41 tests, and all of them pass on both H2 and PostgreSQL 16:

| Layer | What is tested |
|---|---|
| Algorithm unit tests | Min-cost max-flow on textbook graphs, including rerouting through residual edges; feasibility rules (diet, cold chain, radius, expiry window); urgency and distance preferences; batch splitting; the greedy trap |
| Property-based tests | 500 random cities. Both strategies always respect capacity, batch size and feasibility, and min-cost flow is never worse than greedy. Min-cost flow also equals the true maximum, checked against a separate Edmonds-Karp max-flow written only for the test |
| Integration tests (real schema) | A full matching run in one transaction, daily capacity across runs, cancellation returning meals, lifecycle rules, expiry and waste accounting, the distributed lease, optimistic locking, every analytics query |
| API tests (MockMvc) | The full journey from donation to delivery, validation errors, duplicate emails, listing rules, the photo upload round trip and path-traversal protection |
| AWS adapters (no AWS account needed) | S3 presigned URLs are signed for the right bucket, key and lifetime; SNS messages carry the `recipientId` attribute that subscription filters use; the RDS secret format is parsed correctly |

To run the suite against PostgreSQL:

```bash
DB_URL=jdbc:postgresql://localhost:5432/foodbridge DB_USERNAME=foodbridge DB_PASSWORD=foodbridge ./mvnw verify
```

GitHub Actions ([`.github/workflows/ci.yml`](.github/workflows/ci.yml)) runs the suite on H2 and
PostgreSQL 16 on every push, and lints the CloudFormation template.

## 10. Deploying to AWS

> This creates billable resources (RDS, EC2). Delete them when you are done (step 6).

You need an AWS account, the [AWS CLI v2](https://docs.aws.amazon.com/cli/) configured with `aws configure`,
and the [EB CLI](https://docs.aws.amazon.com/elasticbeanstalk/latest/dg/eb-cli3.html) (`pip install awsebcli`).

**1. Find your default VPC and subnets**

```bash
VPC_ID=$(aws ec2 describe-vpcs --filters Name=is-default,Values=true --query 'Vpcs[0].VpcId' --output text)
```

```bash
SUBNETS=$(aws ec2 describe-subnets --filters Name=vpc-id,Values=$VPC_ID --query 'Subnets[].SubnetId' --output text | tr '\t' ',')
```

**2. Create the infrastructure** (RDS takes about 10 minutes)

```bash
aws cloudformation deploy --stack-name foodbridge --template-file infra/foodbridge-stack.yml \
  --capabilities CAPABILITY_IAM --parameter-overrides VpcId=$VPC_ID SubnetIds=$SUBNETS
```

```bash
aws cloudformation describe-stacks --stack-name foodbridge --query 'Stacks[0].Outputs' --output table
```

**3. Build the app**

```bash
./mvnw -B package -DskipTests
```

**4. Create the Elastic Beanstalk environment**

Initialise the app on the Corretto 21 platform (run `eb platform list` if your region names it differently):

```bash
eb init foodbridge --platform corretto-21 --region ap-south-1
```

Tell the EB CLI to deploy the jar by adding this to `.elasticbeanstalk/config.yml`:

```yaml
deploy:
  artifact: target/foodbridge.jar
```

Create a single-instance environment with the stack outputs from step 2:

```bash
eb create foodbridge-prod --single --instance_profile <InstanceProfileName> \
  --vpc.id $VPC_ID --vpc.ec2subnets $SUBNETS --vpc.securitygroups <AppSecurityGroupId> --vpc.publicip \
  --envvars "<EbEnvironmentVariables>"
```

The `prod` profile turns on S3, SNS, Secrets Manager and the 5-minute matching scheduler.

**5. Open it and subscribe a recipient to its alerts**

```bash
eb open
```

```bash
aws sns subscribe --topic-arn <AllocationTopicArn> --protocol email --notification-endpoint ngo@example.org \
  --attributes '{"FilterPolicy":"{\"recipientId\":[{\"numeric\":[\"=\",1]}]}"}'
```

**6. Clean up**

```bash
eb terminate foodbridge-prod
```

```bash
aws s3 rm s3://<PhotoBucketName> --recursive
```

```bash
aws cloudformation delete-stack --stack-name foodbridge
```

The stack keeps a final snapshot of the database (`DeletionPolicy: Snapshot`). Delete the snapshot in
the RDS console if you do not need it.

These environment variables configure the app:

| Variable | Default | Meaning |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | none | `demo` for sample data, `prod` on AWS |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | in-memory H2 | Database, when not using Secrets Manager |
| `FOODBRIDGE_AWS_ENABLED` | `false` | Use S3 + SNS instead of local stand-ins |
| `FOODBRIDGE_AWS_REGION` | SDK default chain | AWS region |
| `FOODBRIDGE_AWS_PHOTO_BUCKET` | none | S3 bucket for photos |
| `FOODBRIDGE_AWS_TOPIC_ARN` | none | SNS topic for allocation events |
| `FOODBRIDGE_AWS_DB_SECRET_ID` | none | Secrets Manager secret with the RDS credentials |
| `FOODBRIDGE_MATCHING_DEFAULT_STRATEGY` | `MIN_COST_FLOW` | Or `GREEDY_EDF` |
| `FOODBRIDGE_MATCHING_MAX_RADIUS_KM` | `15` | Maximum delivery distance |
| `FOODBRIDGE_MATCHING_SAFETY_MARGIN_MINUTES` | `30` | Food must arrive this long before expiry |

## 11. Project structure

```text
FoodBridge/
├── src/main/java/com/foodbridge/
│   ├── matching/        ← the algorithms: pure Java, no Spring, no I/O
│   │   ├── MinCostMaxFlow.java        min-cost max-flow (Dijkstra + potentials)
│   │   ├── MinCostFlowStrategy.java   city → flow network → allocations
│   │   ├── GreedyEdfStrategy.java     baseline for comparison
│   │   ├── MatchingProblem.java       feasibility rules (diet, cold chain, radius, expiry)
│   │   └── ScenarioGenerator.java     reproducible synthetic cities
│   ├── repository/      ← hand-written SQL (JdbcClient), analytics queries
│   ├── service/         ← matching orchestration, transactions, lifecycle rules
│   ├── web/             ← REST controllers, validation, error handling
│   ├── storage/         ← S3 presigned URLs | local disk
│   ├── notification/    ← SNS | log
│   └── config/          ← AWS clients, Secrets Manager DataSource, properties
├── src/main/resources/
│   ├── db/migration/    ← Flyway: schema, constraints, indexes, views
│   ├── db/demo/         ← sample data (demo profile only)
│   └── static/          ← dashboard (plain HTML/JS, no build step)
├── src/test/java/       ← 41 tests: unit, property-based, integration, API, AWS adapters
├── infra/foodbridge-stack.yml   ← CloudFormation
├── .github/workflows/ci.yml     ← CI on H2 + PostgreSQL, cfn-lint
├── docs/ALGORITHM.md            ← algorithm deep dive
├── Dockerfile · docker-compose.yml
└── pom.xml · mvnw
```

## 12. Design decisions and limitations

### Decisions

* Plain SQL instead of JPA. The queries are the core of matching and reporting, so they are written by
  hand, indexed on purpose and kept in one place where they are easy to review.
* The algorithms do not depend on the framework. `matching/` has no Spring or database code, which makes
  it easy to test (the 500-city property tests run in under a second) and to reuse.
* Two concurrency guards. A database lease keeps matching to one server at a time, and optimistic locking
  protects listings from API edits made during a run. Between them, no meal is allocated twice.
* Notifications go out after the commit, so recipients only hear about food that is really saved, and an
  SNS outage cannot lose allocations.
* It works offline. Every AWS dependency has a local stand-in, so anyone can clone and run it in two minutes.

### Known limitations and next steps

* Distances are straight-line (haversine). Road travel times from Amazon Location Service would be the next step.
* There is no authentication yet. The plan is Amazon Cognito with Spring Security, with donor, recipient and admin roles.
* Volunteer drivers are not modelled. Adding them turns matching into a vehicle-routing problem.
* Secrets Manager rotation is not enabled, because it needs a connection-pool refresh on rotation.
* Min-cost flow takes about 2.4 s on a 1,000 × 300 city. Very large cities could be split by area.

## License

[MIT](LICENSE)
