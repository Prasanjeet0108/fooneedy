package com.foodbridge.matching;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Min-cost max-flow using successive shortest augmenting paths, with Dijkstra on
 * reduced costs (Johnson potentials).
 *
 * <p>Finds the largest possible flow from source to sink and, among all maximum flows,
 * one with the smallest total cost. Edge costs must be non-negative when added.
 *
 * <p>Complexity: O(A * E log V), where A is the number of augmentations.
 */
public final class MinCostMaxFlow {

    private static final long INF = Long.MAX_VALUE / 4;

    private static final class Edge {
        final int to;
        final int reverseIndex;
        final long cost;
        final int originalCapacity;
        int capacity;

        Edge(int to, int reverseIndex, int capacity, long cost) {
            this.to = to;
            this.reverseIndex = reverseIndex;
            this.capacity = capacity;
            this.originalCapacity = capacity;
            this.cost = cost;
        }
    }

    /** Handle to an edge added with {@link #addEdge}, used to read the flow on it afterwards. */
    public record EdgeRef(int from, int index) {
    }

    /** Total flow pushed and its total cost. */
    public record Result(long flow, long cost) {
    }

    private final List<List<Edge>> graph;

    public MinCostMaxFlow(int nodeCount) {
        if (nodeCount < 2) {
            throw new IllegalArgumentException("need at least a source and a sink");
        }
        graph = new ArrayList<>(nodeCount);
        for (int i = 0; i < nodeCount; i++) {
            graph.add(new ArrayList<>());
        }
    }

    public EdgeRef addEdge(int from, int to, int capacity, long cost) {
        if (capacity < 0) {
            throw new IllegalArgumentException("capacity must not be negative");
        }
        if (cost < 0) {
            throw new IllegalArgumentException("cost must not be negative");
        }
        if (from == to) {
            throw new IllegalArgumentException("self loops are not supported");
        }
        List<Edge> out = graph.get(from);
        List<Edge> back = graph.get(to);
        out.add(new Edge(to, back.size(), capacity, cost));
        back.add(new Edge(from, out.size() - 1, 0, -cost));
        return new EdgeRef(from, out.size() - 1);
    }

    /** Flow currently assigned to an edge. */
    public int flowOn(EdgeRef ref) {
        Edge e = graph.get(ref.from()).get(ref.index());
        return e.originalCapacity - e.capacity;
    }

    public Result solve(int source, int sink) {
        int n = graph.size();
        long[] potential = new long[n];
        long[] dist = new long[n];
        int[] prevNode = new int[n];
        int[] prevEdge = new int[n];
        long totalFlow = 0;
        long totalCost = 0;

        while (true) {
            Arrays.fill(dist, INF);
            Arrays.fill(prevNode, -1);
            dist[source] = 0;
            PriorityQueue<long[]> queue = new PriorityQueue<>((a, b) -> Long.compare(a[0], b[0]));
            queue.add(new long[]{0, source});

            while (!queue.isEmpty()) {
                long[] top = queue.poll();
                int u = (int) top[1];
                if (top[0] > dist[u]) {
                    continue;
                }
                List<Edge> edges = graph.get(u);
                for (int k = 0; k < edges.size(); k++) {
                    Edge e = edges.get(k);
                    if (e.capacity == 0) {
                        continue;
                    }
                    long reduced = e.cost + potential[u] - potential[e.to];
                    long candidate = dist[u] + reduced;
                    if (candidate < dist[e.to]) {
                        dist[e.to] = candidate;
                        prevNode[e.to] = u;
                        prevEdge[e.to] = k;
                        queue.add(new long[]{candidate, e.to});
                    }
                }
            }

            if (dist[sink] == INF) {
                break;                                   // no augmenting path left: flow is maximal
            }
            for (int v = 0; v < n; v++) {
                if (dist[v] < INF) {
                    potential[v] += dist[v];
                }
            }

            int push = Integer.MAX_VALUE;
            for (int v = sink; v != source; v = prevNode[v]) {
                push = Math.min(push, graph.get(prevNode[v]).get(prevEdge[v]).capacity);
            }
            long pathCost = 0;
            for (int v = sink; v != source; v = prevNode[v]) {
                Edge e = graph.get(prevNode[v]).get(prevEdge[v]);
                e.capacity -= push;
                graph.get(v).get(e.reverseIndex).capacity += push;
                pathCost += e.cost;
            }
            totalFlow += push;
            totalCost += pathCost * push;
        }
        return new Result(totalFlow, totalCost);
    }
}
