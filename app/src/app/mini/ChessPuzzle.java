 
package app.mini;

import android.content.Context;
import java.util.ArrayList;
import java.util.List;

/**
 * Self-contained mini chess engine (move legality, check/checkmate) and 30 mathematically
 * verified easy-to-friendly Mate-in-1 / Mate-in-2 puzzles used by GateActivity for bonus time.
 */
final class ChessPuzzle {
    static final class Puzzle {
        final String name;
        final String fen;
        final int movesToMate;
        /** Compact winning tree: "keyMove|reply1:next,reply2:next" recursively. */
        final String line;

        Puzzle(String name, String fen, int movesToMate, String line) {
            this.name = name;
            this.fen = fen;
            this.movesToMate = movesToMate;
            this.line = line;
        }
    }

    /**
     * All 30 positions verified offline to have:
     * - legal positions with White to move (no pawns on rank 1/8, Black not already in check)
     * - a UNIQUE forcing first move (19 Mate-in-1 + 11 forcing Mate-in-2, zero quiet moves)
     * - exact checkmate against EVERY legal Black defense within movesToMate moves.
     *
     * Encoding of `line`:
     *   "<whiteUci>" (immediate mate)
     *   "<whiteUci>|<blackUci>:<subline>,<blackUci>:<subline>,..."
     */
    static final Puzzle[] ALL = {
        // 1. Scholar's Mate - Mate in 1: 1. Qxf7#
        new Puzzle("Scholar's Mate",
                "r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR", 1,
                "h5f7"),
        // 2. Opera Game (Morphy) - Mate in 2: 1. Qb8+ Nxb8 2. Rd8#
        new Puzzle("Opera Game",
                "4kb1r/p2n1ppp/4q3/4p1B1/4P3/1Q6/PPP2PPP/2KR4", 2,
                "b3b8|d7b8:d1d8"),
        // 3. Back-Rank Rook - Mate in 1: 1. Re8#
        new Puzzle("Back-Rank Rook",
                "6k1/5ppp/8/8/8/8/5PPP/4R1K1", 1,
                "e1e8"),
        // 4. Smothered Mate - Mate in 2: 1. Qg8+ Rxg8 2. Nf7#
        new Puzzle("Smothered Mate",
                "5r1k/6pp/7N/3Q4/8/8/5PPP/6K1", 2,
                "d5g8|f8g8:h6f7"),
        // 5. Arabian Mate - Mate in 1: 1. Rh7#
        new Puzzle("Arabian Mate",
                "7k/5R2/5N2/8/8/8/6PP/6K1", 1,
                "f7h7"),
        // 6. Back-Rank Sacrifice - Mate in 2: 1. Qe8+ Rxe8 2. Rxe8#
        new Puzzle("Back-Rank Sacrifice",
                "3r2k1/5ppp/8/4Q3/8/8/5PPP/4R1K1", 2,
                "e5e8|d8e8:e1e8"),
        // 7. Ladder Mate - Mate in 1: 1. Rb8#
        new Puzzle("Ladder Mate",
                "4k3/R7/8/8/8/8/1R6/6K1", 1,
                "b2b8"),
        // 8. Queen & Bishop Battery - Mate in 2: 1. Qxf7+ Rxf7 2. Re8# (or ...Kh8 2. Qxf8#)
        new Puzzle("Queen & Bishop Battery",
                "5rk1/5ppp/8/8/2B5/5Q2/5PPP/4R1K1", 2,
                "f3f7|f8f7:e1e8,g8h8:f7f8"),
        // 9. Smothered Knight - Mate in 1: 1. Nf7#
        new Puzzle("Smothered Knight",
                "6rk/6pp/7N/8/8/8/5PPP/6K1", 1,
                "h6f7"),
        // 10. Legal's Trap - Mate in 2: 1. Nf6+ gxf6 2. Bxf7#
        new Puzzle("Legal's Trap",
                "r2qkb1r/pp2nppp/3p4/2pNN1B1/2BnP3/3P4/PPP2PPP/R2bK2R", 2,
                "d5f6|g7f6:c4f7"),
        // 11. Bishop-Supported Kiss - Mate in 1: 1. Qxh7#
        new Puzzle("Bishop-Supported Kiss",
                "5rk1/5ppp/6B1/7Q/8/8/6PP/6K1", 1,
                "h5h7"),
        // 12. Corner Mate - Mate in 2: 1. Qxf7+ Kh8 2. Qg8#
        new Puzzle("Corner Mate",
                "6k1/5p2/5Qp1/8/2B5/8/6PP/6K1", 2,
                "f6f7|g8h8:f7g8"),
        // 13. Queen + Knight Strike - Mate in 1: 1. Qxh7#
        new Puzzle("Queen + Knight Strike",
                "r4rk1/ppp2ppp/8/6N1/8/3Q4/PPP2PPP/6K1", 1,
                "d3h7"),
        // 14. Pawn Promotion Sacrifice - Mate in 2: 1. e8=Q+ Rxe8 2. Rxe8#
        new Puzzle("Pawn Promotion",
                "r5k1/4Pppp/8/8/8/8/5PPP/4R1K1", 2,
                "e7e8|a8e8:e1e8"),
        // 15. Bishop + Rook Lift - Mate in 1: 1. Rg3#
        new Puzzle("Bishop + Rook Lift",
                "5rk1/5p1p/5B2/8/8/7R/5PPP/6K1", 1,
                "h3g3"),
        // 16. Double Rook Sacrifice - Mate in 2: 1. Rxd8+ Rxd8 2. Rxd8#
        new Puzzle("Double Rook Sacrifice",
                "r2r2k1/5ppp/8/8/8/8/3R1PPP/3R2K1", 2,
                "d2d8|a8d8:d1d8"),
        // 17. Queenside Battery - Mate in 1: 1. Qxb7#
        new Puzzle("Queenside Battery",
                "1kr5/ppp5/8/8/8/1Q6/1R3PPP/6K1", 1,
                "b3b7"),
        // 18. Rook Deflection - Mate in 2: 1. Qxb8+ Rd8 2. Qxd8#
        new Puzzle("Rook Deflection",
                "1n2kb1r/p2r1ppp/4q3/4p1B1/4P3/1Q6/PPP2PPP/2KR4", 2,
                "b3b8|d7d8:b8d8"),
        // 19. Diagonal Ambush - Mate in 1: 1. Qf8#
        new Puzzle("Diagonal Ambush",
                "k7/pp6/2B5/8/8/Q7/PP3PPP/6K1", 1,
                "a3f8"),
        // 20. Deflecting the Guard - Mate in 2: 1. Qxd8+ Rxd8 2. Rxd8#
        new Puzzle("Deflecting the Guard",
                "2r3k1/5ppp/8/8/3Q4/8/5PPP/3R2K1", 2,
                "d4d8|c8d8:d1d8"),
        // 21. Pawn-Guarded Finish - Mate in 1: 1. Qg7#
        new Puzzle("Pawn-Guarded Finish",
                "6k1/5p1p/5PpQ/8/8/8/6PP/6K1", 1,
                "h6g7"),
        // 22. Pinned Back Rank - Mate in 2: 1. Qxe8+ Rxe8 2. Rxe8#
        new Puzzle("Pinned Back Rank",
                "2r1r1k1/5ppp/8/8/8/4Q3/5PPP/3RR1K1", 2,
                "e3e8|c8e8:e1e8"),
        // 23. Corridor Rook - Mate in 1: 1. Rh8#
        new Puzzle("Corridor Rook",
                "k7/8/1K6/8/8/8/7R/8", 1,
                "h2h8"),
        // 24. Corner Rook - Mate in 1: 1. Ra8#
        new Puzzle("Corner Rook",
                "5k2/R4p2/5K2/8/8/8/8/8", 1,
                "a7a8"),
        // 25. Pinned-Pawn Knight Mate - Mate in 1: 1. Ng6#
        new Puzzle("Knight & Rook Pin",
                "6rk/4N1pp/8/8/8/7R/5PPP/6K1", 1,
                "e7g6"),
        // 26. Queen & Bishop Queenside - Mate in 1: 1. Qxc7#
        new Puzzle("Queenside Strike",
                "2kr4/ppp5/8/8/5B2/2Q5/PPP2PPP/6K1", 1,
                "c3c7"),
        // 27. Corridor Queen - Mate in 1: 1. Qc8#
        new Puzzle("Corridor Queen",
                "6k1/5ppp/8/8/2Q5/8/5PPP/6K1", 1,
                "c4c8"),
        // 28. King & Queen Edge - Mate in 1: 1. Qg7#
        new Puzzle("King & Queen Edge",
                "7k/8/5KQ1/8/8/8/8/8", 1,
                "g6g7"),
        // 29. Knight & Queen Strike - Mate in 1: 1. Nf7#
        new Puzzle("Knight & Queen Mate",
                "r5rk/5ppp/7N/8/8/3Q4/5PPP/6K1", 1,
                "h6f7"),
        // 30. Damiano Kiss - Mate in 1: 1. Qxf8#
        new Puzzle("Damiano Kiss",
                "5r1k/6pp/5Q2/8/6P1/8/5P1P/6K1", 1,
                "f6f8"),
    };

    private static final String P_IDX = "chess_idx";
    private static final int[][] DIRS_R = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int[][] DIRS_B = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    private static final int[][] DIRS_K = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    private static final int[][] KNIGHT = {{2, 1}, {2, -1}, {-2, 1}, {-2, -1}, {1, 2}, {1, -2}, {-1, 2}, {-1, -2}};

    static int currentIndex(Context c) {
        Prefs.init(c);
        int idx = Prefs.i(P_IDX, 0);
        if (idx < 0 || idx >= ALL.length) idx = 0;
        return idx;
    }

    static Puzzle current(Context c) {
        return ALL[currentIndex(c)];
    }

    static void advance(Context c) {
        Prefs.init(c);
        Prefs.put(P_IDX, (currentIndex(c) + 1) % ALL.length);
    }

    /** Board uses index 0 = a8 ... 63 = h1; '.' = empty, uppercase = White, lowercase = Black. */
    static char[] parseFen(String placement) {
        char[] b = new char[64];
        for (int i = 0; i < 64; i++) b[i] = '.';
        String[] rows = placement.split("/");
        for (int r = 0; r < 8 && r < rows.length; r++) {
            int col = 0;
            String row = rows[r];
            for (int i = 0; i < row.length() && col < 8; i++) {
                char ch = row.charAt(i);
                if (ch >= '1' && ch <= '8') col += ch - '0';
                else b[r * 8 + col++] = ch;
            }
        }
        return b;
    }

    static boolean isWhite(char ch) { return ch >= 'A' && ch <= 'Z'; }
    static boolean isBlack(char ch) { return ch >= 'a' && ch <= 'z'; }
    static boolean sideMatch(char ch, boolean white) { return white ? isWhite(ch) : isBlack(ch); }

    static int sqIndex(String uciSq) {
        int col = uciSq.charAt(0) - 'a';
        int row = '8' - uciSq.charAt(1);
        return row * 8 + col;
    }

    static String sqName(int sq) {
        return "" + (char) ('a' + (sq % 8)) + (char) ('8' - (sq / 8));
    }

    static int fromSq(String uci) { return sqIndex(uci.substring(0, 2)); }
    static int toSq(String uci) { return sqIndex(uci.substring(2, 4)); }

    static int findKing(char[] b, boolean white) {
        char k = white ? 'K' : 'k';
        for (int i = 0; i < 64; i++) if (b[i] == k) return i;
        return -1;
    }

    static boolean isAttacked(char[] b, int sq, boolean byWhite) {
        int r = sq / 8, c = sq % 8;
        int pr = byWhite ? r + 1 : r - 1;
        char pawn = byWhite ? 'P' : 'p';
        if (pr >= 0 && pr < 8) {
            if (c > 0 && b[pr * 8 + c - 1] == pawn) return true;
            if (c < 7 && b[pr * 8 + c + 1] == pawn) return true;
        }
        char kn = byWhite ? 'N' : 'n';
        for (int[] d : KNIGHT) {
            int nr = r + d[0], nc = c + d[1];
            if (nr >= 0 && nr < 8 && nc >= 0 && nc < 8 && b[nr * 8 + nc] == kn) return true;
        }
        char kg = byWhite ? 'K' : 'k';
        for (int[] d : DIRS_K) {
            int nr = r + d[0], nc = c + d[1];
            if (nr >= 0 && nr < 8 && nc >= 0 && nc < 8 && b[nr * 8 + nc] == kg) return true;
        }
        char rk = byWhite ? 'R' : 'r', qn = byWhite ? 'Q' : 'q', bs = byWhite ? 'B' : 'b';
        for (int[] d : DIRS_R) {
            int nr = r + d[0], nc = c + d[1];
            while (nr >= 0 && nr < 8 && nc >= 0 && nc < 8) {
                char ch = b[nr * 8 + nc];
                if (ch != '.') {
                    if (ch == rk || ch == qn) return true;
                    break;
                }
                nr += d[0]; nc += d[1];
            }
        }
        for (int[] d : DIRS_B) {
            int nr = r + d[0], nc = c + d[1];
            while (nr >= 0 && nr < 8 && nc >= 0 && nc < 8) {
                char ch = b[nr * 8 + nc];
                if (ch != '.') {
                    if (ch == bs || ch == qn) return true;
                    break;
                }
                nr += d[0]; nc += d[1];
            }
        }
        return false;
    }

    static boolean inCheck(char[] b, boolean white) {
        int k = findKing(b, white);
        return k >= 0 && isAttacked(b, k, !white);
    }

    static char[] applyMove(char[] b, int from, int to) {
        char[] nb = b.clone();
        char pc = nb[from];
        nb[from] = '.';
        // Auto-promote pawns to Queen when reaching the back rank.
        if (pc == 'P' && to / 8 == 0) pc = 'Q';
        else if (pc == 'p' && to / 8 == 7) pc = 'q';
        nb[to] = pc;
        return nb;
    }

    static List<Integer> legalTargetsFrom(char[] b, int from, boolean white) {
        List<Integer> out = new ArrayList<>();
        if (from < 0 || from >= 64) return out;
        char ch = b[from];
        if (!sideMatch(ch, white)) return out;
        int r = from / 8, c = from % 8;
        char t = Character.toLowerCase(ch);
        if (t == 'p') {
            int dr = white ? -1 : 1;
            int nr = r + dr;
            if (nr >= 0 && nr < 8) {
                int fwd = nr * 8 + c;
                if (b[fwd] == '.') {
                    if (!inCheck(applyMove(b, from, fwd), white)) out.add(fwd);
                    int sr = white ? 6 : 1;
                    int nr2 = r + 2 * dr;
                    if (r == sr && b[nr2 * 8 + c] == '.') {
                        int fwd2 = nr2 * 8 + c;
                        if (!inCheck(applyMove(b, from, fwd2), white)) out.add(fwd2);
                    }
                }
                for (int dc : new int[]{-1, 1}) {
                    int nc = c + dc;
                    if (nc >= 0 && nc < 8) {
                        int cap = nr * 8 + nc;
                        if (b[cap] != '.' && !sideMatch(b[cap], white)) {
                            if (!inCheck(applyMove(b, from, cap), white)) out.add(cap);
                        }
                    }
                }
            }
        } else if (t == 'n') {
            for (int[] d : KNIGHT) {
                int nr = r + d[0], nc = c + d[1];
                if (nr >= 0 && nr < 8 && nc >= 0 && nc < 8) {
                    int to = nr * 8 + nc;
                    if ((b[to] == '.' || !sideMatch(b[to], white))
                            && !inCheck(applyMove(b, from, to), white)) out.add(to);
                }
            }
        } else if (t == 'k') {
            for (int[] d : DIRS_K) {
                int nr = r + d[0], nc = c + d[1];
                if (nr >= 0 && nr < 8 && nc >= 0 && nc < 8) {
                    int to = nr * 8 + nc;
                    if ((b[to] == '.' || !sideMatch(b[to], white))
                            && !inCheck(applyMove(b, from, to), white)) out.add(to);
                }
            }
        } else {
            int[][] dirs = t == 'r' ? DIRS_R : (t == 'b' ? DIRS_B : DIRS_K);
            for (int[] d : dirs) {
                int nr = r + d[0], nc = c + d[1];
                while (nr >= 0 && nr < 8 && nc >= 0 && nc < 8) {
                    int to = nr * 8 + nc;
                    if (b[to] == '.') {
                        if (!inCheck(applyMove(b, from, to), white)) out.add(to);
                    } else {
                        if (!sideMatch(b[to], white) && !inCheck(applyMove(b, from, to), white)) out.add(to);
                        break;
                    }
                    nr += d[0]; nc += d[1];
                }
            }
        }
        return out;
    }

    static boolean isCheckmate(char[] b, boolean whiteToMove) {
        if (!inCheck(b, whiteToMove)) return false;
        for (int i = 0; i < 64; i++) {
            if (sideMatch(b[i], whiteToMove) && !legalTargetsFrom(b, i, whiteToMove).isEmpty()) return false;
        }
        return true;
    }

    /** Stateful session stepping through a single verified puzzle. */
    static final class Session {
        final Puzzle puzzle;
        char[] board;
        String node;
        int movesLeft;
        int lastFrom = -1, lastTo = -1;
        int badFrom = -1, badTo = -1;
        int hintFrom = -1;
        int attempts;
        boolean solved;
        boolean awaitingBlack;
        private char[] undoBoard;
        private String undoNode;
        private int undoMovesLeft, undoLastFrom, undoLastTo;

        Session(Puzzle p) {
            this.puzzle = p;
            reset();
        }

        void reset() {
            board = parseFen(puzzle.fen);
            node = puzzle.line;
            movesLeft = puzzle.movesToMate;
            lastFrom = -1;
            lastTo = -1;
            badFrom = -1;
            badTo = -1;
            hintFrom = -1;
            solved = false;
            awaitingBlack = false;
            undoBoard = null;
        }

        String expectedWhiteMove() {
            if (node == null || node.isEmpty()) return null;
            int bar = node.indexOf('|');
            return bar < 0 ? node : node.substring(0, bar);
        }

        /** Result codes for a White move attempt. */
        static final int RES_ILLEGAL = 0, RES_WRONG = 1, RES_CORRECT_WAIT_BLACK = 2, RES_CHECKMATE = 3;

        int tryWhiteMove(int from, int to) {
            if (solved || awaitingBlack) return RES_ILLEGAL;
            List<Integer> legal = legalTargetsFrom(board, from, true);
            if (!legal.contains(to)) return RES_ILLEGAL;

            String uci = sqName(from) + sqName(to);
            char[] next = applyMove(board, from, to);

            // Always accept any legal immediate checkmate (handles alternate mates like Damiano's g5/g7).
            if (isCheckmate(next, false)) {
                board = next;
                lastFrom = from;
                lastTo = to;
                badFrom = -1;
                badTo = -1;
                hintFrom = -1;
                movesLeft = 0;
                solved = true;
                return RES_CHECKMATE;
            }

            String expected = expectedWhiteMove();
            if (expected != null && expected.equals(uci)) {
                board = next;
                lastFrom = from;
                lastTo = to;
                badFrom = -1;
                badTo = -1;
                hintFrom = -1;
                movesLeft = Math.max(1, movesLeft - 1);
                awaitingBlack = true;
                return RES_CORRECT_WAIT_BLACK;
            }

            // Wrong move: show briefly, let caller snap back to retry.
            undoBoard = board;
            undoNode = node;
            undoMovesLeft = movesLeft;
            undoLastFrom = lastFrom;
            undoLastTo = lastTo;
            board = next;
            badFrom = from;
            badTo = to;
            lastFrom = from;
            lastTo = to;
            attempts++;
            return RES_WRONG;
        }

        void revertWrong() {
            if (undoBoard != null) {
                board = undoBoard;
                node = undoNode;
                movesLeft = undoMovesLeft;
                lastFrom = undoLastFrom;
                lastTo = undoLastTo;
                undoBoard = null;
            }
            badFrom = -1;
            badTo = -1;
        }

        /** Executes Black's forced defense after a correct non-mate White move. */
        boolean playBlackReply() {
            if (!awaitingBlack || node == null) return false;
            int bar = node.indexOf('|');
            if (bar < 0) { awaitingBlack = false; return false; }
            String branches = node.substring(bar + 1);
            String chosenReply = null;
            String chosenSub = null;
            String starSub = null;
            for (String entry : splitTopLevel(branches, ',')) {
                int colon = entry.indexOf(':');
                if (colon <= 0) continue;
                String rep = entry.substring(0, colon);
                String sub = entry.substring(colon + 1);
                if ("*".equals(rep)) {
                    starSub = sub;
                } else if (chosenReply == null && isLegalUci(rep, false)) {
                    chosenReply = rep;
                    chosenSub = sub;
                }
            }
            // Fallback for wildcard branch (e.g. Damiano's Rook slides).
            if (chosenReply == null && starSub != null) {
                outer:
                for (int sq = 0; sq < 64; sq++) {
                    if (!isBlack(board[sq])) continue;
                    for (int to : legalTargetsFrom(board, sq, false)) {
                        chosenReply = sqName(sq) + sqName(to);
                        chosenSub = starSub;
                        break outer;
                    }
                }
            }
            if (chosenReply == null) {
                awaitingBlack = false;
                return false;
            }
            int bf = fromSq(chosenReply), bt = toSq(chosenReply);
            board = applyMove(board, bf, bt);
            lastFrom = bf;
            lastTo = bt;
            node = chosenSub;
            awaitingBlack = false;
            return true;
        }

        private boolean isLegalUci(String uci, boolean white) {
            if (uci == null || uci.length() < 4) return false;
            return legalTargetsFrom(board, fromSq(uci), white).contains(toSq(uci));
        }

        void revealHint() {
            String exp = expectedWhiteMove();
            if (exp != null && exp.length() >= 4) hintFrom = fromSq(exp);
        }

        private static List<String> splitTopLevel(String s, char sep) {
            List<String> out = new ArrayList<>();
            int start = 0;
            int depth = 0;
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '|') depth++;
                else if (c == sep && depth == 0) {
                    out.add(s.substring(start, i));
                    start = i + 1;
                }
            }
            if (start <= s.length()) out.add(s.substring(start));
            return out;
        }
    }
}
