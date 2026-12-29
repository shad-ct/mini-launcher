package app.mini;

import java.util.HashSet;
import java.util.Set;

/** Standalone JVM test verifying all puzzles in ChessPuzzle.java without an Android device. */
public class ChessTest {
    static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError("FAIL: " + msg);
    }

    public static void main(String[] args) {
        check(ChessPuzzle.ALL.length >= 1, "No puzzles found");
        Set<String> fens = new HashSet<>();
        Set<String> names = new HashSet<>();
        int m1 = 0, m2 = 0, m3 = 0;

        for (int i = 0; i < ChessPuzzle.ALL.length; i++) {
            ChessPuzzle.Puzzle p = ChessPuzzle.ALL[i];
            check(fens.add(p.fen), "Duplicate FEN: " + p.name);
            check(names.add(p.name), "Duplicate name: " + p.name);
            if (p.movesToMate == 1) m1++;
            else if (p.movesToMate == 2) m2++;
            else if (p.movesToMate == 3) m3++;
            else throw new AssertionError("Unexpected depth " + p.movesToMate + " in " + p.name);

            ChessPuzzle.Session s = new ChessPuzzle.Session(p);
            check(ChessPuzzle.findKing(s.board, true) >= 0, p.name + ": missing white king");
            check(ChessPuzzle.findKing(s.board, false) >= 0, p.name + ": missing black king");
            check(!ChessPuzzle.inCheck(s.board, false), p.name + ": black already in check");
            check(!ChessPuzzle.isCheckmate(s.board, true), p.name + ": white already mated");
            for (int c = 0; c < 8; c++) {
                check(s.board[c] != 'P' && s.board[c] != 'p', p.name + ": pawn on rank 8");
                check(s.board[56 + c] != 'P' && s.board[56 + c] != 'p', p.name + ": pawn on rank 1");
            }

            String key = s.expectedWhiteMove();
            int wrongFrom = -1, wrongTo = -1;
            for (int sq = 0; sq < 64; sq++) {
                if (!ChessPuzzle.isWhite(s.board[sq])) continue;
                for (int to : ChessPuzzle.legalTargetsFrom(s.board, sq, true)) {
                    String uci = ChessPuzzle.sqName(sq) + ChessPuzzle.sqName(to);
                    if (!uci.equals(key)) {
                        check(!ChessPuzzle.isCheckmate(ChessPuzzle.applyMove(s.board, sq, to), false),
                                p.name + ": unexpected alternate M1 " + uci);
                        if (wrongFrom < 0) { wrongFrom = sq; wrongTo = to; }
                    }
                }
            }
            check(wrongFrom >= 0, p.name + ": expected at least one non-winning legal move");

            char[] before = s.board.clone();
            check(s.tryWhiteMove(wrongFrom, wrongTo) == ChessPuzzle.Session.RES_WRONG, p.name + ": wrong move result");
            check(s.attempts == 1, p.name + ": attempts counter");
            s.revertWrong();
            check(new String(s.board).equals(new String(before)), p.name + ": board revert mismatch");
            check(s.tryWhiteMove(wrongFrom, wrongFrom) == ChessPuzzle.Session.RES_ILLEGAL, p.name + ": same square");

            s.revealHint();
            check(s.hintFrom == ChessPuzzle.fromSq(key), p.name + ": hint origin mismatch");

            if (p.movesToMate == 2) {
                char[] after1 = ChessPuzzle.applyMove(s.board, ChessPuzzle.fromSq(key), ChessPuzzle.toSq(key));
                check(ChessPuzzle.inCheck(after1, false), p.name + ": M2 key move should give check");
            }

            int step = 0;
            while (!s.solved) {
                step++;
                check(step <= p.movesToMate, p.name + ": exceeded movesToMate");
                String w = s.expectedWhiteMove();
                int res = s.tryWhiteMove(ChessPuzzle.fromSq(w), ChessPuzzle.toSq(w));
                if (step < p.movesToMate) {
                    check(res == ChessPuzzle.Session.RES_CORRECT_WAIT_BLACK, p.name + ": step " + step);
                    check(s.playBlackReply(), p.name + ": missing black reply");
                } else {
                    check(res == ChessPuzzle.Session.RES_CHECKMATE, p.name + ": final step not checkmate");
                }
            }
            check(ChessPuzzle.isCheckmate(s.board, false), p.name + ": final board not checkmate");

            if (p.name.equals("Queen & Bishop Battery")) {
                ChessPuzzle.Session s2 = new ChessPuzzle.Session(p);
                check(s2.tryWhiteMove(ChessPuzzle.fromSq("f3f7"), ChessPuzzle.toSq("f3f7"))
                        == ChessPuzzle.Session.RES_CORRECT_WAIT_BLACK, "Qxf7+ branch");
                s2.board = ChessPuzzle.applyMove(s2.board, ChessPuzzle.fromSq("g8h8"), ChessPuzzle.toSq("g8h8"));
                s2.node = "f7f8";
                s2.awaitingBlack = false;
                check(s2.tryWhiteMove(ChessPuzzle.fromSq("f7f8"), ChessPuzzle.toSq("f7f8"))
                        == ChessPuzzle.Session.RES_CHECKMATE, "Qxf8# branch");
            }
            if (p.name.equals("Pawn Promotion")) {
                ChessPuzzle.Session s2 = new ChessPuzzle.Session(p);
                s2.tryWhiteMove(ChessPuzzle.fromSq("e7e8"), ChessPuzzle.toSq("e7e8"));
                check(s2.board[ChessPuzzle.toSq("e7e8")] == 'Q', "pawn must auto-promote to Q");
            }

            s.reset();
            check(!s.solved && new String(s.board).equals(new String(before)), p.name + ": reset mismatch");
        }
        System.out.println("ChessTest PASS: " + ChessPuzzle.ALL.length + " puzzles (" + m1 + " M1, " + m2 + " M2, " + m3 + " M3)");
    }
}
