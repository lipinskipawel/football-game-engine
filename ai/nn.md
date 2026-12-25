# Network structure (`io.github.lipinskipawel.board.nn`)

This file describes how the value network is built and computed, so the code can be changed or optimised without
changing its output. `GoldenTest` is the correctness check: it compares values within 1e-4 and requires the exact
same active inputs for 97 reference positions in `ai/src/test/resources/nn/golden.tsv`. Any optimisation must keep
it green.

## Classes and data flow

```
FootballBitBoard ──FootballBitBoardAdapter.toPosition──▶ Position ──FeatureEncoder.encode──▶ (int[] active, lineCount)
                                                                                                  │
                                                                ValueNetwork.evaluate ◀───────────┘ ──▶ float in [-1, 1]
```

| Class                     | Role                                                                                 |
|---------------------------|--------------------------------------------------------------------------------------|
| `PitchGeometry`           | Static tables: node coordinates, adjacency, walls, line numbering, 180° rotation.    |
| `Position`                | Mutable board state: `boolean[316]` drawn lines, drawn-line count per node, ball, side to move. |
| `FootballBitBoardAdapter` | Builds a `Position` from a `FootballBitBoard` (checks all 316 lines through `isDirectionOpen`). |
| `FeatureEncoder`          | `Position` → sparse list of active input indices + `lineCount`.                      |
| `ValueNetwork`            | Loads the weights and runs the forward pass. Immutable, thread safe.                 |

## Pitch numbering (`PitchGeometry`)

- 105 nodes. Field points `x ∈ 0..8`, `y ∈ 0..10` have id `11·x + y` (0..98); the centre is 49.
- Goal nodes: `99..101` = `(3..5, -1)`, ONE's own goal; `102..104` = `(3..5, 11)`, TWO's own goal.
- Adjacency: the 8 neighbours (king moves), except the diagonals from a goal corner into the field
  (99–22, 101–66, 102–32, 104–76).
- Walls: the side lines, the goal lines outside the goal mouth (x < 3 or x ≥ 5), and the goal outlines. Walls are
  never inputs, but they count as drawn lines.
- 316 playable lines, numbered by `i = 1..104`, `j = 0..i-1` over adjacent non-wall pairs. This order is the order
  of input indices `0..315` and must not change.
- Rotation: `(x, y) → (8 - x, 10 - y)`. `rotateNode` and `rotateLine` are precomputed tables.
- Mapping to `FootballBitBoard` (`y * 9 + x` on a 9×13 grid, y = 0 is the top goal): same `x`, `y_net = y_board - 1`.
  Direction indices N=0, NE=1, …, NW=7 are the same on both. Goal nodes are sinks in `FootballBitBoard` (all
  directions blocked), so the adapter reads a line into a goal from its field end.
- Sides: the first player of `FootballBitBoard` (`isFirstToMove()`, attacks the top goal) is `TWO`; the second
  is `ONE`.

## Input encoding (`FeatureEncoder`)

6301 binary inputs. They are always seen from the side to move: when TWO is to move, lines and nodes are rotated 180°.

| Index range                 | Count     | Meaning                                                          |
|-----------------------------|-----------|------------------------------------------------------------------|
| `0..315`                    | 316       | Drawn playable line (rotated index when TWO is to move).         |
| `316 + 57·slot + t`         | 105 × 57  | Exactly one per node slot `0..104`; slot is the rotated node for TWO. |

For a node, `t = 56` if its turn distance is 7 or more, otherwise `t = 8·distance + max(freeCount - 1, 0)`,
with `distance ∈ 0..6` and `freeCount - 1 ∈ 0..7`.

- So `active.length == lineCount + 105`: line inputs first (ascending source line), then one input per node slot.
- `lineCount` = number of drawn playable lines (walls excluded). It selects the bucket.
- `freeCount(node)` = `degree - walls - drawnAtNode`, **minus 2 more for goal centres 100 and 103**. The network
  was trained with this quirk, so it has to stay.
- `isTouched(node)` = the node has a wall or a drawn line. The ball bounces on touched nodes (the turn continues)
  and stops on untouched ones.
- Turn distance (`turnDistances`): number of turns the side to move needs to bring the ball to a node, on the
  unrotated board, capped at 7. It is a level-by-level flood fill. Level 1 is everything reachable in the current
  turn: from the ball, walk along undrawn lines, and keep walking only through touched nodes. Each untouched node
  reached at level L seeds level L + 1 with its free neighbours. The ball's own node is set to 0 at the end.
  Unreached nodes keep 7.

## Weight file (`256_32_32_net4`)

Raw little-endian `float32`, no header, 6,564,992 bytes = 1,641,248 floats. `load` rejects any other size.
Read in this order:

| Block       | Shape (floats)          | Offset (floats)          | Index                        |
|-------------|-------------------------|--------------------------|------------------------------|
| `W1`        | 6301 × 256 = 1,613,056  | 0                        | `W1[input * 256 + unit]`     |
| `b1`        | 256                     | 1,613,056                |                              |
| bucket `k` (k = 0, 1, 2), 9,312 floats each, starting at `1,613,312 + 9,312·k`:                                    |||
| `W2[k]`     | 256 × 32 = 8,192        | +0                       | `W2[in * 32 + out]`          |
| `W3[k]`     | 32 × 32 = 1,024         | +8,192                   | `W3[in * 32 + out]`          |
| `Wout[k]`   | 32                      | +9,216                   |                              |
| `b2[k]`     | 32                      | +9,248                   |                              |
| `b3[k]`     | 32                      | +9,280                   |                              |

## Forward pass (`ValueNetwork.evaluateUnchecked`)

```
h[u]  = b1[u] + Σ_{a ∈ active} W1[a·256 + u]        u ∈ 0..255   (sparse sum: ~105..420 rows of 256)
h[u]  = max(h[u], 0)²                                squared ReLU
k     = lineCount < 60 ? 0 : lineCount < 100 ? 1 : 2
a2[o] = leaky(Σ_j h[j] · W2[k][j·32 + o] + b2[k][o])  o ∈ 0..31
a3[o] = b3[k][o] + Σ_j a2[j] · W3[k][j·32 + o]        no activation here
v     = fastTanh(Σ_o Wout[k][o] · leaky(a3[o]))       no output bias
leaky(x)    = x < 0 ? 0.01·x : x
fastTanh(x) = ±1 beyond ±4.95, else x(135135 + x²(17325 + x²(378 + x²))) / (135135 + x²(62370 + x²(3150 + 28x²)))
```

`v` is the value for the side to move: 1 = winning. A search scores the move that led to a position as `-v`.

## Where the time goes (for optimisation)

All computation is `float` and nothing is cached between calls. Each `evaluate(FootballBitBoard)` does all of this:

1. **Adapter:** a new `Position`, then 316 `isDirectionOpen` calls plus a `direction(a, b)` lookup for each line
   (`direction` loops over the 8 directions).
2. **Encoder:** `turnDistances` allocates several `boolean[105]` arrays per level (up to 6 levels, plus inner
   frontier loops), each scanning all 105 nodes and their neighbour lists. `encode` allocates the `active` array.
3. **Layer 1:** `b1.clone()` and then one 256-float row of `W1` added for every active input (`lineCount + 105` rows,
   about 6.4 MB of weights in total, so mostly cache misses). This is the dominant cost.
4. **Layer 2:** 256 × 32 multiply-adds; the inner loop walks `W2` with stride 32 (column access).
5. **Layers 3 and output:** 32 × 32 + 32, negligible.

The structure leaves room for the usual ideas: incremental (NNUE-style) accumulator updates for `h` when one line
is drawn or undrawn (the line inputs change by one, but node inputs can change all over the board because turn
distances are global), transposing `W2` for contiguous access, reusing buffers instead of allocating, building
features straight from the bitboard without `Position`, and quantisation (int16/int8). Anything that changes
float summation order may shift values slightly. `GoldenTest` allows 1e-4.

## Behaviour that must be kept

- Inputs are valid only after a complete turn, with the game not over (`evaluate(FootballBitBoard)` throws if it
  is over). Output on positions where the side to move can score this turn is meaningless: callers decide those
  by the rules.
- In `FootballBitBoard` a ball run into a dead end hands the turn to the opponent. Under the rules the network was
  trained with, the player who ran into the dead end **loses** (`NetPlay.winner` in the tests).

## Tests

| Test                  | Checks                                                                                  |
|-----------------------|-----------------------------------------------------------------------------------------|
| `GoldenTest`          | 97 reference positions: identical active inputs, value within 1e-4, turn ends on `FootballBitBoard`. |
| `PitchGeometryTest`   | 105 nodes, 316 lines, rotation, same playable lines as `FootballBitBoard`.              |
| `ValueNetworkTest`    | Weight-file size and encoder invariants.                                                |
| `WinningPositionTest` | A late, won position is rated within 0.1 of 1, and play-outs confirm the win.           |

`golden.tsv` columns: move notation (`'0'..'7'` = N..NW, `,` ends a turn, `-` = start position; the side ONE moves
first), side to move (1 = ONE, 2 = TWO), line count, value, comma-separated sorted active inputs.
