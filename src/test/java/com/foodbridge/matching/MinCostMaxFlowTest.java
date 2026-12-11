package com.foodbridge.matching;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MinCostMaxFlowTest {

    @Test
    void findsMaximumFlowWithMinimumCost() {
        //      (2,1)       (1,3)
        //   0 ───────► 1 ───────► 3
        //   │          │(1,1)     ▲
        //   │(1,2)     ▼          │(2,1)
        //   └────────► 2 ─────────┘
        MinCostMaxFlow g = new MinCostMaxFlow(4);
        g.addEdge(0, 1, 2, 1);
        g.addEdge(0, 2, 1, 2);
        g.addEdge(1, 2, 1, 1);
        g.addEdge(1, 3, 1, 3);
        g.addEdge(2, 3, 2, 1);

        MinCostMaxFlow.Result result = g.solve(0, 3);

        assertThat(result.flow()).isEqualTo(3);
        assertThat(result.cost()).isEqualTo(10);   // 0-1-3 (4) + 0-1-2-3 (3) + 0-2-3 (3)
    }

    @Test
    void reroutesEarlierFlowThroughResidualEdges() {
        // The cheapest first path (s-a-x-t) blocks b, whose only exit is x.
        // The algorithm must undo a->x (reverse edge) and send a->y instead.
        int s = 0, a = 1, b = 2, x = 3, y = 4, t = 5;
        MinCostMaxFlow g = new MinCostMaxFlow(6);
        g.addEdge(s, a, 1, 0);
        g.addEdge(s, b, 1, 0);
        MinCostMaxFlow.EdgeRef ax = g.addEdge(a, x, 1, 1);
        MinCostMaxFlow.EdgeRef ay = g.addEdge(a, y, 1, 2);
        MinCostMaxFlow.EdgeRef bx = g.addEdge(b, x, 1, 1);
        g.addEdge(x, t, 1, 0);
        g.addEdge(y, t, 1, 0);

        MinCostMaxFlow.Result result = g.solve(s, t);

        assertThat(result.flow()).isEqualTo(2);
        assertThat(result.cost()).isEqualTo(3);
        assertThat(g.flowOn(ax)).isZero();
        assertThat(g.flowOn(ay)).isEqualTo(1);
        assertThat(g.flowOn(bx)).isEqualTo(1);
    }

    @Test
    void noPathMeansNoFlow() {
        MinCostMaxFlow g = new MinCostMaxFlow(3);
        g.addEdge(0, 1, 5, 1);
        assertThat(g.solve(0, 2)).isEqualTo(new MinCostMaxFlow.Result(0, 0));
    }

    @Test
    void rejectsInvalidEdges() {
        MinCostMaxFlow g = new MinCostMaxFlow(3);
        assertThatThrownBy(() -> g.addEdge(0, 1, 1, -1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> g.addEdge(0, 1, -1, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> g.addEdge(1, 1, 1, 1)).isInstanceOf(IllegalArgumentException.class);
    }
}
