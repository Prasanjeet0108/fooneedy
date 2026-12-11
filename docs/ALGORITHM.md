# The matching algorithm

This page covers how FoodBridge decides who gets which food, why the obvious approach fails, and why
the algorithm it uses is optimal.

## 1. The problem, formally

Input, at time `now`:

* Listings `L₁ … Lₙ`. Each has a pickup location, `meals` (how many meals are left), a diet type
  (`VEG` / `NON_VEG`), whether it needs refrigeration, and an `expiresAt` time.
* Recipients `R₁ … Rₘ`. Each has a location, `capacity` (the meals it can still take today, which SQL
  computes as daily capacity minus what it already received), accepted diets, and whether it has a fridge.
* Rules ([`MatchingRules`](../src/main/java/com/foodbridge/matching/MatchingRules.java)): average
  courier speed (20 km/h), handling time (15 min), safety margin (30 min) and maximum radius (15 km).

A delivery `Lᵢ → Rⱼ` is *feasible* when all of these hold:

| Rule | Condition |
|---|---|
| Diet | `Rⱼ` accepts `Lᵢ`'s diet type |
| Cold chain | if `Lᵢ` needs refrigeration, `Rⱼ` has a fridge |
| Distance | `haversine(Lᵢ, Rⱼ) ≤ maxRadiusKm` |
| Freshness | `now + eta(Lᵢ, Rⱼ) + safetyMargin ≤ Lᵢ.expiresAt`, where `eta = handling + ⌈distance / speed × 60⌉` minutes |

The output is a set of assignments `(Lᵢ, Rⱼ, k)`, each meaning *send k meals of Lᵢ to Rⱼ*, such that

* every assignment is feasible,
* the meals taken from `Lᵢ` add up to at most `Lᵢ.meals` (so a batch can be split),
* the meals sent to `Rⱼ` add up to at most `Rⱼ.capacity`.

The first goal is to deliver as many meals as possible. Among all plans that reach that maximum, the
best one sends the food that expires sooner and uses shorter trips.

## 2. The greedy baseline and why it fails

[`GreedyEdfStrategy`](../src/main/java/com/foodbridge/matching/GreedyEdfStrategy.java) does what a human
dispatcher would do:

```text
sort listings by expiresAt (Earliest Deadline First)
for each listing:
    for each feasible recipient, nearest first:
        give min(meals left, room left)
```

It runs in O(n log n + routes) and is easy to explain. It fails because it commits early: each decision
makes sense on its own, but it can take the only recipient that a later listing could have used.

### Worked example

```text
Listing A: 10 warm meals, expires in 2 h, at point P
Listing B: 10 meals that need a fridge, expires in 5 h, 1 km north of P

R1: fridge, room for 10, 1 km north of P (next to B)
R2: no fridge, room for 10, 2 km south of P
```

The feasible routes are `A→R1` (1 km), `A→R2` (2 km) and `B→R1` (0 km). `B→R2` is not feasible, because
R2 has no fridge.

* Greedy: A expires first and R1 is its nearest recipient, so it sends `A→R1 (10)`. R1 is now full, and B
  has no other feasible recipient, so 10 meals are wasted.
* Optimal: `A→R2 (10)` and `B→R1 (10)`. All 20 meals are saved, at the cost of A travelling 1 km further.

This is the unit test `StrategyBehaviourTest.greedyFallsIntoTheTrap`. In 100 random 80 × 40 cities,
greedy saved fewer meals than the optimal plan in 88 of them.

## 3. Modelling it as a flow network

The matching problem is a transportation problem, a classic network-flow problem.
[`MinCostFlowStrategy`](../src/main/java/com/foodbridge/matching/MinCostFlowStrategy.java) builds this graph:

```text
           capacity = meals            capacity = min(meals, room)         capacity = room
           cost = urgency(Lᵢ)          cost = distance(Lᵢ, Rⱼ)             cost = 0
 SOURCE ─────────────────────► Lᵢ ─────────────────────────────► Rⱼ ─────────────────────► SINK
                                     (only for feasible routes)
```

* One unit of flow is one meal.
* The flow through `SOURCE → Lᵢ` is how many meals of `Lᵢ` are given away (at most `meals`).
* The flow through `Rⱼ → SINK` is how many meals `Rⱼ` receives (at most its `room` for today).
* The flow on `Lᵢ → Rⱼ` is the assignment itself. Edges exist only for feasible routes, so every flow is a valid plan.

Every valid plan is also a flow, so the maximum flow equals the maximum number of meals that can be
saved. Flow conservation and the edge capacities express exactly the problem's constraints, which makes
the reduction exact.

### Costs: choosing among the maximum plans

Usually many plans save the maximum number of meals, and the edge costs pick the best one:

* Distance cost on `Lᵢ → Rⱼ`: the distance in units of 10 m, per meal. This minimises total meal-kilometres.
* Urgency cost on `SOURCE → Lᵢ`: `minutesToExpiry × urgencyMetersPerMinute / 10`. When capacity is scarce,
  sending food that expires later costs more, so the solver saves the food that is about to spoil and
  leaves food with time left for the next run. With the default weight, one minute of remaining shelf
  life is worth 20 m of travel.

All costs are non-negative integers, which keeps the solver exact and lets it use Dijkstra.

## 4. Solving it: successive shortest paths

[`MinCostMaxFlow`](../src/main/java/com/foodbridge/matching/MinCostMaxFlow.java):

```text
potential[v] = 0 for all v
repeat:
    run Dijkstra from SOURCE on the residual graph with reduced costs
        c'(u,v) = c(u,v) + potential[u] − potential[v]        (always ≥ 0)
    if SINK is unreachable: stop. The flow is maximum.
    potential[v] += dist[v] for every reachable v
    push the bottleneck capacity along the shortest SOURCE→SINK path
```

* Residual edges let a later path undo an earlier decision. In the worked example, the solver may first
  send `A→R1`. When it then routes B, the cheapest augmenting path is `SOURCE→B→R1→(undo A→R1)→A→R2→SINK`,
  and that is how min-cost flow gets out of the greedy trap. The test for this is
  `MinCostMaxFlowTest.reroutesEarlierFlowThroughResidualEdges`.
* Johnson potentials keep every reduced cost non-negative even though residual edges have negative costs,
  so each iteration can use Dijkstra (O(E log V)) instead of Bellman-Ford (O(VE)).
* Correctness: successive shortest paths keeps the invariant that the current flow is a minimum-cost
  flow for its value. When no augmenting path remains, the flow is maximum (by the max-flow/min-cut
  theorem), so the result is a minimum-cost maximum flow.
* Complexity: O(A · E log V), where A is the number of augmentations and E is roughly the number of
  feasible routes. Measured times are 5 ms for 80 listings × 40 recipients, 0.7 s for 400 × 200 and
  2.4 s for 1,000 × 300 (about 160,000 routes).

## 5. How we know it is right

[`StrategyPropertyTest`](../src/test/java/com/foodbridge/matching/StrategyPropertyTest.java) generates
500 random cities. For both strategies it checks that:

1. every assignment uses a feasible route and moves a positive number of meals;
2. no listing gives away more meals than it has;
3. no recipient receives more than its capacity.

It also checks that min-cost flow saves at least as many meals as greedy, and that it saves exactly the
maximum possible. The maximum comes from a separate, deliberately simple Edmonds-Karp max-flow written
only for the test.

## 6. From algorithm to production

The algorithm itself is pure Java with no I/O. [`MatchingService`](../src/main/java/com/foodbridge/service/MatchingService.java)
wraps it for real use:

1. Take a database lease, so one server matches at a time.
2. Expire overdue listings (`UPDATE … WHERE expires_at <= now`).
3. Load the open listings and each recipient's remaining capacity for today (SQL).
4. Build the `MatchingProblem` and solve it.
5. In one transaction, record the run, decrement listings with optimistic locking and insert allocations.
6. After the commit, publish notifications to SNS.

Every run is stored in `matching_run`, so `GET /api/analytics/strategies` can compare the strategies on
production data as well as in simulation.
