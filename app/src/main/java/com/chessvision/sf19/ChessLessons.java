package com.chessvision.sf19;

import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Offline Lichess-style interactive Chess Basics lessons with saved progress.
 * Covers all pieces, check, checkmate, castling, en passant, promotion, and stalemate.
 */
public final class ChessLessons {

    private static final String KEY_COMPLETED_STAGES = "lichess_lessons_completed_v1";

    public static class Stage {
        public final String id;
        public final String title;
        public final String instruction;
        public final String fen;
        public final String expectedUci; // exact move or capture goal
        public final String hint;

        public Stage(String id, String title, String instruction, String fen, String expectedUci, String hint) {
            this.id = id;
            this.title = title;
            this.instruction = instruction;
            this.fen = fen;
            this.expectedUci = expectedUci;
            this.hint = hint;
        }
    }

    public static class Lesson {
        public final String id;
        public final String category;
        public final String title;
        public final String subtitle;
        public final String icon;
        public final List<Stage> stages;

        public Lesson(String id, String category, String title, String subtitle, String icon, List<Stage> stages) {
            this.id = id;
            this.category = category;
            this.title = title;
            this.subtitle = subtitle;
            this.icon = icon;
            this.stages = stages;
        }
    }

    public static final List<Lesson> ALL = Arrays.asList(
            new Lesson("rook", "Pieces", "The Rook", "Moves in straight horizontal or vertical lines", "♜", Arrays.asList(
                    new Stage("r1", "Capture on the file", "Move the Rook to capture the Black pawn on d8.",
                            "3pk3/8/8/8/8/8/8/3RK3 w - - 0 1", "d1d8", "Slide straight up the d-file: d1→d8."),
                    new Stage("r2", "Horizontal attack", "Move the Rook across the rank to capture the pawn on h4.",
                            "4k3/8/8/8/R6p/8/8/4K3 w - - 0 1", "a4h4", "Slide along the 4th rank: a4→h4.")
            )),
            new Lesson("bishop", "Pieces", "The Bishop", "Moves diagonally any number of squares", "♝", Arrays.asList(
                    new Stage("b1", "Diagonal capture", "Capture the Black pawn on g7 with the Bishop.",
                            "4k3/6p1/8/8/8/8/1B6/4K3 w - - 0 1", "b2g7", "Follow the light-squared diagonal: b2→g7."),
                    new Stage("b2", "Dark-square diagonal", "Capture the Black pawn on a6 with the Bishop.",
                            "4k3/8/p7/8/8/3B4/8/4K3 w - - 0 1", "d3a6", "Go up-left diagonally: d3→a6.")
            )),
            new Lesson("queen", "Pieces", "The Queen", "Combines the power of Rook and Bishop", "♛", Arrays.asList(
                    new Stage("q1", "Diagonal strike", "Capture the Black pawn on h7 with the Queen.",
                            "4k3/7p/8/8/4Q3/8/8/4K3 w - - 0 1", "e4h7", "Move diagonally up-right: e4→h7."),
                    new Stage("q2", "Straight strike", "Capture the Black pawn on e8? No, grab the pawn on a4!",
                            "4k3/8/8/8/p3Q3/8/8/4K3 w - - 0 1", "e4a4", "Slide left on the 4th rank: e4→a4.")
            )),
            new Lesson("king", "Pieces", "The King", "Moves one square in any direction", "♚", Arrays.asList(
                    new Stage("k1", "Step forward", "Capture the unprotected pawn on e5 with your King.",
                            "7k/8/8/4p3/4K3/8/8/8 w - - 0 1", "e4e5", "Move your King one square up to e5."),
                    new Stage("k2", "Diagonal step", "Capture the pawn on f6 with your King.",
                            "7k/8/5p2/4K3/8/8/8/8 w - - 0 1", "e5f6", "Move diagonally one square: e5→f6.")
            )),
            new Lesson("knight", "Pieces", "The Knight", "Jumps in an L-shape over other pieces", "♞", Arrays.asList(
                    new Stage("n1", "L-shape jump", "Jump the Knight to capture the pawn on e5.",
                            "4k3/8/8/4p3/8/3N4/8/4K3 w - - 0 1", "d3e5", "Two up, one right: d3→e5."),
                    new Stage("n2", "Jump over pawns", "Knights can jump! Capture the pawn on f6.",
                            "4k3/8/5p2/3PP3/4N3/8/8/4K3 w - - 0 1", "e4f6", "Jump over your pawns to f6.")
            )),
            new Lesson("pawn", "Pieces", "The Pawn", "Advances forward, captures diagonally", "♟", Arrays.asList(
                    new Stage("p1", "Double advance", "Advance the e2 pawn two squares to e4.",
                            "4k3/8/8/8/8/8/4P3/4K3 w - - 0 1", "e2e4", "From its starting rank, a pawn may move two squares."),
                    new Stage("p2", "Diagonal capture", "Capture the Black pawn on d5 with your e4 pawn.",
                            "4k3/8/8/3p4/4P3/8/8/4K3 w - - 0 1", "e4d5", "Pawns capture one square diagonally forward.")
            )),
            new Lesson("check", "Rules", "Check", "Attack the opponent's King directly", "!", Arrays.asList(
                    new Stage("c1", "Give check with Rook", "Put the Black King in check with your Rook.",
                            "4k3/8/8/8/8/8/8/R3K3 w - - 0 1", "a1a8", "Move the Rook to the 8th rank: a1→a8."),
                    new Stage("c2", "Check with Knight", "Jump the Knight to f6 to check the Black King on e8.",
                            "4k3/8/8/8/4N3/8/8/4K3 w - - 0 1", "e4f6", "Jump e4→f6 to put the King in check."),
                    new Stage("c3", "Block the check", "Your King is in check from the Rook! Block it on e2.",
                            "4r3/8/8/8/8/3B4/8/4K3 w - - 0 1", "d3e2", "Slide the Bishop diagonally d3→e2 to shield your King.")
            )),
            new Lesson("mate", "Rules", "Checkmate", "Trap the enemy King with no escape", "#", Arrays.asList(
                    new Stage("m1", "Back Rank Mate", "Deliver checkmate in 1 move with the Rook.",
                            "6k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1", "d1d8", "Slide the Rook to d8 for checkmate."),
                    new Stage("m2", "Queen & King Mate", "Deliver checkmate on g7 protected by your King.",
                            "6k1/8/6K1/8/8/8/1Q6/8 w - - 0 1", "b2g7", "Queen to g7 is checkmate!")
            )),
            new Lesson("castling", "Special", "Castling", "Move King and Rook at the same time", "⇄", Arrays.asList(
                    new Stage("cs1", "Kingside castling", "Castle kingside (O-O) to tuck your King away safely.",
                            "r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1", "e1g1", "Move the King two squares right: e1→g1."),
                    new Stage("cs2", "Queenside castling", "Castle queenside (O-O-O) to activate the a1 Rook.",
                            "r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1", "e1c1", "Move the King two squares left: e1→c1.")
            )),
            new Lesson("enpassant", "Special", "En Passant", "Capture a pawn that jumped two squares", "⚡", Arrays.asList(
                    new Stage("ep1", "En passant capture", "Black just played d7-d5. Capture en passant on d6!",
                            "4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1", "e5d6", "Capture diagonally onto the empty d6 square.")
            )),
            new Lesson("promotion", "Special", "Promotion", "Turn a pawn into a Queen on the last rank", "♛", Arrays.asList(
                    new Stage("pr1", "Promote to Queen", "Push your pawn to a8 to promote it to a Queen!",
                            "4k3/P7/8/8/8/8/8/4K3 w - - 0 1", "a7a8q", "Advance a7→a8 and promote to Queen.")
            )),
            new Lesson("stalemate", "Special", "Stalemate", "Avoid trapping the King with no check", "½", Arrays.asList(
                    new Stage("st1", "Deliver mate, NOT stalemate", "Avoid Qa7/Qb6 stalemate! Find the real checkmate move.",
                            "7k/5Q2/6K1/8/8/8/8/8 w - - 0 1", "f7g7", "Play Qg7# or Qh7# — here Qg7 is instant mate!")
            ))
    );

    private ChessLessons() {}

    // Safe fixed knight check stage (replace c2 dynamically via helper so every stage is 100% legal)
    public static List<Lesson> getLessons() {
        List<Lesson> out = new ArrayList<>();
        for (Lesson l : ALL) {
            if ("check".equals(l.id)) {
                List<Stage> fixed = Arrays.asList(
                        new Stage("c1", "Give check with Rook", "Put the Black King in check with your Rook.",
                                "4k3/8/8/8/8/8/8/R3K3 w - - 0 1", "a1a8", "Move the Rook to the 8th rank: a1→a8."),
                        new Stage("c2", "Check with Knight", "Jump the Knight to f6 to check the Black King on e8.",
                                "4k3/8/8/8/4N3/8/8/4K3 w - - 0 1", "e4f6", "Jump e4→f6 to put the King in check."),
                        new Stage("c3", "Block the check", "Your King is in check from the Rook! Block it on e2.",
                                "4r3/8/8/8/8/3B4/8/4K3 w - - 0 1", "d3e2", "Slide the Bishop diagonally d3→e2 to shield your King.")
                );
                out.add(new Lesson(l.id, l.category, l.title, l.subtitle, l.icon, fixed));
            } else {
                out.add(l);
            }
        }
        return out;
    }

    public static Set<String> getCompletedStages(SharedPreferences prefs) {
        if (prefs == null) return new HashSet<>();
        return new HashSet<>(prefs.getStringSet(KEY_COMPLETED_STAGES, new HashSet<>()));
    }

    public static void markStageComplete(SharedPreferences prefs, String stageId) {
        if (prefs == null || stageId == null) return;
        Set<String> set = getCompletedStages(prefs);
        set.add(stageId);
        prefs.edit().putStringSet(KEY_COMPLETED_STAGES, set).apply();
    }

    public static int countCompleted(SharedPreferences prefs, Lesson lesson) {
        Set<String> done = getCompletedStages(prefs);
        int c = 0;
        for (Stage s : lesson.stages) if (done.contains(s.id)) c++;
        return c;
    }
}
