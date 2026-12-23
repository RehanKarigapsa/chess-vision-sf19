package com.chessvision.sf19;

import java.util.ArrayList;
import java.util.List;
import java.util.Stack;

/**
 * Pure Java chess rules engine supporting legal move generation, FEN, SAN,
 * castling, en passant, promotion, and undo.
 */
public class ChessGame {

    public static class Move {
        public final int fromRow, fromCol, toRow, toCol;
        public final char promotion; // '\0', 'q', 'r', 'b', 'n'
        public final boolean isCastleKing;
        public final boolean isCastleQueen;
        public final boolean isEnPassant;

        public Move(int fr, int fc, int tr, int tc, char promo, boolean ck, boolean cq, boolean ep) {
            this.fromRow = fr;
            this.fromCol = fc;
            this.toRow = tr;
            this.toCol = tc;
            this.promotion = promo;
            this.isCastleKing = ck;
            this.isCastleQueen = cq;
            this.isEnPassant = ep;
        }

        public String toUci() {
            String base = sqName(fromRow, fromCol) + sqName(toRow, toCol);
            return promotion != '\0' ? base + promotion : base;
        }

        public String fromSq() {
            return sqName(fromRow, fromCol);
        }

        public String toSq() {
            return sqName(toRow, toCol);
        }
    }

    private static class StateSnapshot {
        char[][] board = new char[8][8];
        boolean whiteTurn;
        boolean wk, wq, bk, bq;
        int wRookKCol, wRookQCol, bRookKCol, bRookQCol;
        int epRow, epCol;
        int halfMove, fullMove;
        String lastSan;
        Move lastMove;
    }

    // board[row][col]: row 0 = rank 8, row 7 = rank 1; col 0 = 'a', col 7 = 'h'
    private char[][] board = new char[8][8];
    private boolean whiteTurn = true;
    private boolean wk = true, wq = true, bk = true, bq = true;
    private int wRookKCol = 7, wRookQCol = 0, bRookKCol = 7, bRookQCol = 0;
    private boolean chess960 = false;
    private int epRow = -1, epCol = -1;
    private int halfMove = 0, fullMove = 1;
    private final Stack<StateSnapshot> history = new Stack<>();
    private final List<String> sanHistory = new ArrayList<>();
    private final List<String> uciHistory = new ArrayList<>();
    private final List<String> readableHistory = new ArrayList<>();
    private final List<String> positionKeys = new ArrayList<>();
    private final List<String> moveComments = new ArrayList<>();
    private String headerEvent = "Chess Vision SF19";
    private String headerWhite = "White";
    private String headerBlack = "Black";
    private String headerWhiteElo = "";
    private String headerBlackElo = "";
    private String headerResult = "*";
    private String initialFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";
    private Move lastMove = null;

    public ChessGame() {
        reset();
    }

    public static String sqName(int row, int col) {
        return "" + (char) ('a' + col) + (char) ('8' - row);
    }

    public static int[] parseSq(String sq) {
        if (sq == null || sq.length() < 2) return null;
        int col = sq.charAt(0) - 'a';
        int row = '8' - sq.charAt(1);
        if (row < 0 || row > 7 || col < 0 || col > 7) return null;
        return new int[]{row, col};
    }

    public void reset() {
        this.chess960 = false;
        this.headerEvent = "Chess Vision SF19";
        this.headerWhite = "White";
        this.headerBlack = "Black";
        this.headerWhiteElo = "";
        this.headerBlackElo = "";
        this.headerResult = "*";
        this.initialFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";
        loadFen(this.initialFen);
    }

    public void resetToStartPreservingHeaders() {
        String ev = this.headerEvent;
        String wh = this.headerWhite;
        String bl = this.headerBlack;
        String we = this.headerWhiteElo;
        String be = this.headerBlackElo;
        String res = this.headerResult;
        String init = this.initialFen;
        boolean c960 = this.chess960;
        loadFen(init != null && !init.isEmpty() ? init : "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1");
        this.chess960 = c960;
        this.headerEvent = ev;
        this.headerWhite = wh;
        this.headerBlack = bl;
        this.headerWhiteElo = we;
        this.headerBlackElo = be;
        this.headerResult = res;
        this.initialFen = init;
    }

    public boolean isChess960() {
        return chess960;
    }

    public void startChess960(int id) {
        int n = ((id % 960) + 960) % 960;
        char[] back = new char[8];
        int b1 = (n % 4) * 2 + 1; n /= 4;
        back[b1] = 'B';
        int b2 = (n % 4) * 2; n /= 4;
        back[b2] = 'B';
        int qIdx = n % 6; n /= 6;
        int emptyCount = 0;
        for (int i = 0; i < 8; i++) {
            if (back[i] == 0) {
                if (emptyCount == qIdx) { back[i] = 'Q'; break; }
                emptyCount++;
            }
        }
        int[][] knTable = {{0,1},{0,2},{0,3},{0,4},{1,2},{1,3},{1,4},{2,3},{2,4},{3,4}};
        int[] kn = knTable[n % 10];
        int[] rem = new int[5];
        int ri = 0;
        for (int i = 0; i < 8; i++) if (back[i] == 0) rem[ri++] = i;
        back[rem[kn[0]]] = 'N';
        back[rem[kn[1]]] = 'N';
        int[] rkr = new int[3];
        int ki = 0;
        for (int i = 0; i < 8; i++) if (back[i] == 0) rkr[ki++] = i;
        back[rkr[0]] = 'R';
        back[rkr[1]] = 'K';
        back[rkr[2]] = 'R';

        String wRank = new String(back);
        String bRank = wRank.toLowerCase(java.util.Locale.US);
        String cast = "" + (char) ('A' + rkr[2]) + (char) ('A' + rkr[0])
                + (char) ('a' + rkr[2]) + (char) ('a' + rkr[0]);
        this.chess960 = (rkr[1] != 4 || rkr[0] != 0 || rkr[2] != 7);
        loadFen(bRank + "/pppppppp/8/8/8/8/PPPPPPPP/" + wRank + " w " + cast + " - 0 1");
        if (this.chess960) {
            this.headerEvent = "Chess960 #" + (((id % 960) + 960) % 960);
        }
    }

    public boolean loadFen(String fen) {
        if (fen == null || fen.trim().isEmpty()) return false;
        String[] parts = fen.trim().split("\\s+");
        if (parts.length < 4) return false;

        char[][] newBoard = new char[8][8];
        String[] rows = parts[0].split("/");
        if (rows.length != 8) return false;

        for (int r = 0; r < 8; r++) {
            int c = 0;
            for (int i = 0; i < rows[r].length(); i++) {
                char ch = rows[r].charAt(i);
                if (Character.isDigit(ch)) {
                    int empty = ch - '0';
                    for (int k = 0; k < empty && c < 8; k++) newBoard[r][c++] = '.';
                } else if ("pnbrqkPNBRQK".indexOf(ch) >= 0) {
                    if (c >= 8) return false;
                    newBoard[r][c++] = ch;
                } else {
                    return false;
                }
            }
            if (c != 8) return false;
        }

        board = newBoard;
        whiteTurn = parts[1].equals("w");

        int wKingCol = findKingCol(7, 'K');
        int bKingCol = findKingCol(0, 'k');
        wRookKCol = 7; wRookQCol = 0; bRookKCol = 7; bRookQCol = 0;
        wk = false; wq = false; bk = false; bq = false;

        String castling = parts[2];
        if (!"-".equals(castling)) {
            for (int i = 0; i < castling.length(); i++) {
                char ch = castling.charAt(i);
                if (ch == 'K') { wk = true; wRookKCol = findOuterRook(7, 'R', wKingCol, true); }
                else if (ch == 'Q') { wq = true; wRookQCol = findOuterRook(7, 'R', wKingCol, false); }
                else if (ch == 'k') { bk = true; bRookKCol = findOuterRook(0, 'r', bKingCol, true); }
                else if (ch == 'q') { bq = true; bRookQCol = findOuterRook(0, 'r', bKingCol, false); }
                else if (ch >= 'A' && ch <= 'H') {
                    int col = ch - 'A';
                    chess960 = true;
                    if (col > wKingCol) { wk = true; wRookKCol = col; }
                    else { wq = true; wRookQCol = col; }
                } else if (ch >= 'a' && ch <= 'h') {
                    int col = ch - 'a';
                    chess960 = true;
                    if (col > bKingCol) { bk = true; bRookKCol = col; }
                    else { bq = true; bRookQCol = col; }
                }
            }
        }

        if (!parts[3].equals("-") && parts[3].length() == 2) {
            int[] ep = parseSq(parts[3]);
            if (ep != null) {
                epRow = ep[0];
                epCol = ep[1];
            } else {
                epRow = -1;
                epCol = -1;
            }
        } else {
            epRow = -1;
            epCol = -1;
        }

        halfMove = parts.length > 4 ? safeParseInt(parts[4], 0) : 0;
        fullMove = parts.length > 5 ? safeParseInt(parts[5], 1) : 1;
        history.clear();
        sanHistory.clear();
        uciHistory.clear();
        readableHistory.clear();
        positionKeys.clear();
        moveComments.clear();
        positionKeys.add(positionKey());
        lastMove = null;
        return true;
    }

    private int findKingCol(int row, char kingChar) {
        for (int c = 0; c < 8; c++) if (board[row][c] == kingChar) return c;
        return 4;
    }

    private int findOuterRook(int row, char rookChar, int kingCol, boolean kingside) {
        if (kingside) {
            for (int c = 7; c > kingCol; c--) if (board[row][c] == rookChar) return c;
            return 7;
        } else {
            for (int c = 0; c < kingCol; c++) if (board[row][c] == rookChar) return c;
            return 0;
        }
    }

    private String positionKey() {
        return buildPlacement(board) + "|" + (whiteTurn ? "w" : "b") + "|" + wk + wq + bk + bq + "|" + epRow + "," + epCol;
    }

    private static int safeParseInt(String s, int def) {
        try {
            return Integer.parseInt(s);
        } catch (Exception e) {
            return def;
        }
    }

    public String getFen() {
        StringBuilder sb = new StringBuilder();
        for (int r = 0; r < 8; r++) {
            int empty = 0;
            for (int c = 0; c < 8; c++) {
                char p = board[r][c];
                if (p == '.') {
                    empty++;
                } else {
                    if (empty > 0) {
                        sb.append(empty);
                        empty = 0;
                    }
                    sb.append(p);
                }
            }
            if (empty > 0) sb.append(empty);
            if (r < 7) sb.append('/');
        }
        sb.append(whiteTurn ? " w " : " b ");
        StringBuilder cast = new StringBuilder();
        if (wk) cast.append('K');
        if (wq) cast.append('Q');
        if (bk) cast.append('k');
        if (bq) cast.append('q');
        sb.append(cast.length() == 0 ? "-" : cast.toString());
        sb.append(' ');
        sb.append(epRow >= 0 ? sqName(epRow, epCol) : "-");
        sb.append(' ').append(halfMove).append(' ').append(fullMove);
        return sb.toString();
    }

    public char getPiece(int row, int col) {
        return board[row][col];
    }

    public boolean isWhiteTurn() {
        return whiteTurn;
    }

    public Move getLastMove() {
        return lastMove;
    }

    public List<String> getSanHistory() {
        return new ArrayList<>(sanHistory);
    }

    public List<String> getUciHistory() {
        return new ArrayList<>(uciHistory);
    }

    public List<String> getReadableHistory() {
        return new ArrayList<>(readableHistory);
    }

    public void toggleTurn() {
        whiteTurn = !whiteTurn;
        epRow = -1;
        epCol = -1;
    }

    public static boolean isWhitePiece(char p) {
        return p >= 'A' && p <= 'Z';
    }

    public static boolean isPieceOfColor(char p, boolean white) {
        if (p == '.') return false;
        return white ? isWhitePiece(p) : !isWhitePiece(p);
    }

    public List<Move> getLegalMovesForSquare(int row, int col) {
        List<Move> out = new ArrayList<>();
        for (Move m : getLegalMoves()) {
            if (m.fromRow == row && m.fromCol == col) {
                out.add(m);
            }
        }
        return out;
    }

    public void setSquare(int row, int col, char piece) {
        if (row >= 0 && row < 8 && col >= 0 && col < 8) {
            board[row][col] = piece;
        }
    }

    public void clearBoard() {
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                board[r][c] = '.';
            }
        }
        board[0][4] = 'k';
        board[7][4] = 'K';
        wk = false; wq = false; bk = false; bq = false;
        epRow = -1; epCol = -1;
        history.clear();
        sanHistory.clear();
        uciHistory.clear();
        readableHistory.clear();
        lastMove = null;
    }

    public void setWhiteTurn(boolean white) {
        this.whiteTurn = white;
        epRow = -1;
        epCol = -1;
    }

    public int getMaterialBalance() {
        int score = 0;
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                char p = board[r][c];
                int v = pieceVal(Character.toUpperCase(p));
                if (p >= 'A' && p <= 'Z') score += v;
                else if (p >= 'a' && p <= 'z') score -= v;
            }
        }
        return score;
    }

    private static int pieceVal(char u) {
        switch (u) {
            case 'Q': return 9;
            case 'R': return 5;
            case 'B': case 'N': return 3;
            case 'P': return 1;
            default: return 0;
        }
    }

    public List<Move> getLegalMoves() {
        List<Move> pseudo = generatePseudoMoves(whiteTurn);
        List<Move> legal = new ArrayList<>();
        for (Move m : pseudo) {
            StateSnapshot snap = captureSnapshot();
            applyMoveRaw(m);
            boolean inCheck = isKingInCheck(!whiteTurn); // side that just moved
            restoreSnapshot(snap);
            if (!inCheck) legal.add(m);
        }
        return legal;
    }

    public boolean makeUciMove(String uci) {
        if (uci == null || uci.length() < 4) return false;
        for (Move m : getLegalMoves()) {
            if (m.toUci().equalsIgnoreCase(uci)) {
                return makeMove(m);
            }
        }
        return false;
    }

    public boolean makeMove(Move m) {
        String san = formatSan(m);
        String readableBase = formatReadableMoveBase(m);
        StateSnapshot snap = captureSnapshot();
        snap.lastSan = san;
        snap.lastMove = lastMove;
        history.push(snap);

        applyMoveRaw(m);
        lastMove = m;
        if (isKingInCheck(whiteTurn)) {
            boolean mate = getLegalMoves().isEmpty();
            san += mate ? "#" : "+";
            readableBase += mate ? ", checkmate" : ", check";
        }
        sanHistory.add(san);
        uciHistory.add(m.toUci());
        readableHistory.add(readableBase);
        moveComments.add("");
        positionKeys.add(positionKey());
        return true;
    }

    public boolean undo() {
        if (history.isEmpty()) return false;
        StateSnapshot snap = history.pop();
        restoreSnapshot(snap);
        lastMove = snap.lastMove;
        if (!sanHistory.isEmpty()) sanHistory.remove(sanHistory.size() - 1);
        if (!uciHistory.isEmpty()) uciHistory.remove(uciHistory.size() - 1);
        if (!readableHistory.isEmpty()) readableHistory.remove(readableHistory.size() - 1);
        if (!moveComments.isEmpty()) moveComments.remove(moveComments.size() - 1);
        if (positionKeys.size() > 1) positionKeys.remove(positionKeys.size() - 1);
        return true;
    }

    public boolean isThreefoldRepetition() {
        if (positionKeys.isEmpty()) return false;
        String cur = positionKeys.get(positionKeys.size() - 1);
        int count = 0;
        for (String k : positionKeys) {
            if (cur.equals(k)) count++;
        }
        return count >= 3;
    }

    public void setCastlingRights(boolean wk, boolean wq, boolean bk, boolean bq) {
        this.wk = wk; this.wq = wq; this.bk = bk; this.bq = bq;
    }

    public boolean isWhiteKingsideCastle() { return wk; }
    public boolean isWhiteQueensideCastle() { return wq; }
    public boolean isBlackKingsideCastle() { return bk; }
    public boolean isBlackQueensideCastle() { return bq; }

    public void setEnPassantSquare(int row, int col) {
        this.epRow = row;
        this.epCol = col;
    }

    public void setMoveCounters(int half, int full) {
        this.halfMove = Math.max(0, half);
        this.fullMove = Math.max(1, full);
    }

    public void setHeaders(String event, String white, String black) {
        if (event != null && !event.trim().isEmpty()) this.headerEvent = event.trim();
        if (white != null && !white.trim().isEmpty()) this.headerWhite = white.trim();
        if (black != null && !black.trim().isEmpty()) this.headerBlack = black.trim();
    }

    public String getHeaderEvent() { return headerEvent; }
    public String getHeaderWhite() { return headerWhite; }
    public String getHeaderBlack() { return headerBlack; }
    public String getHeaderWhiteElo() { return headerWhiteElo; }
    public String getHeaderBlackElo() { return headerBlackElo; }
    public String getHeaderResult() { return headerResult; }
    public String getInitialFen() { return initialFen; }

    public void setMoveComment(int plyIdx, String comment) {
        if (plyIdx >= 0 && plyIdx < moveComments.size()) {
            moveComments.set(plyIdx, comment == null ? "" : comment.trim());
        }
    }

    public String getMoveComment(int plyIdx) {
        return (plyIdx >= 0 && plyIdx < moveComments.size()) ? moveComments.get(plyIdx) : "";
    }

    private String formatReadableMoveBase(Move m) {
        if (m.isCastleKing) return "Castle kingside";
        if (m.isCastleQueen) return "Castle queenside";
        char piece = Character.toLowerCase(board[m.fromRow][m.fromCol]);
        boolean isCapture = board[m.toRow][m.toCol] != '.' || m.isEnPassant;
        String pieceName = pieceWord(piece);
        String target = sqName(m.toRow, m.toCol);
        String text = pieceName + (isCapture ? " takes " : " to ") + target;
        if (m.promotion != '\0') {
            text += ", promote to " + pieceWord(Character.toLowerCase(m.promotion));
        }
        return text;
    }

    public String formatReadableUci(String uci) {
        if (uci == null || uci.length() < 4) return "";
        for (Move m : getLegalMoves()) {
            if (m.toUci().equalsIgnoreCase(uci)) {
                String base = formatReadableMoveBase(m);
                StateSnapshot snap = captureSnapshot();
                applyMoveRaw(m);
                if (isKingInCheck(whiteTurn)) {
                    base += getLegalMoves().isEmpty() ? ", checkmate" : ", check";
                }
                restoreSnapshot(snap);
                return base;
            }
        }
        // Fallback if move not found in current legal list
        int[] from = parseSq(uci.substring(0, 2));
        if (from != null) {
            char p = Character.toLowerCase(board[from[0]][from[1]]);
            if (p != '.') return pieceWord(p) + " to " + uci.substring(2, 4);
        }
        return "";
    }

    public String formatReadablePv(String pvUci) {
        if (pvUci == null || pvUci.trim().isEmpty()) return "";
        String[] moves = pvUci.trim().split("\\s+");
        ChessGame sim = new ChessGame();
        sim.loadFen(getFen());
        StringBuilder sb = new StringBuilder();
        int limit = Math.min(4, moves.length);
        for (int i = 0; i < limit; i++) {
            String r = sim.formatReadableUci(moves[i]);
            if (r.isEmpty()) break;
            if (sb.length() > 0) sb.append(" -> ");
            sb.append(r);
            if (!sim.makeUciMove(moves[i])) break;
        }
        return sb.toString();
    }

    private static String pieceWord(char lower) {
        switch (lower) {
            case 'k': return "King";
            case 'q': return "Queen";
            case 'r': return "Rook";
            case 'b': return "Bishop";
            case 'n': return "Knight";
            default: return "Pawn";
        }
    }

    private StateSnapshot captureSnapshot() {
        StateSnapshot s = new StateSnapshot();
        for (int r = 0; r < 8; r++) System.arraycopy(board[r], 0, s.board[r], 0, 8);
        s.whiteTurn = whiteTurn;
        s.wk = wk; s.wq = wq; s.bk = bk; s.bq = bq;
        s.wRookKCol = wRookKCol; s.wRookQCol = wRookQCol;
        s.bRookKCol = bRookKCol; s.bRookQCol = bRookQCol;
        s.epRow = epRow;
        s.epCol = epCol;
        s.halfMove = halfMove;
        s.fullMove = fullMove;
        return s;
    }

    private void restoreSnapshot(StateSnapshot s) {
        for (int r = 0; r < 8; r++) System.arraycopy(s.board[r], 0, board[r], 0, 8);
        whiteTurn = s.whiteTurn;
        wk = s.wk; wq = s.wq; bk = s.bk; bq = s.bq;
        wRookKCol = s.wRookKCol; wRookQCol = s.wRookQCol;
        bRookKCol = s.bRookKCol; bRookQCol = s.bRookQCol;
        epRow = s.epRow;
        epCol = s.epCol;
        halfMove = s.halfMove;
        fullMove = s.fullMove;
    }

    private void applyMoveRaw(Move m) {
        char piece = board[m.fromRow][m.fromCol];
        char captured = board[m.toRow][m.toCol];

        if (m.isCastleKing || m.isCastleQueen) {
            int r = whiteTurn ? 7 : 0;
            int rookCol = m.isCastleKing ? (whiteTurn ? wRookKCol : bRookKCol) : (whiteTurn ? wRookQCol : bRookQCol);
            char kingCh = whiteTurn ? 'K' : 'k';
            char rookCh = whiteTurn ? 'R' : 'r';
            int kingDest = m.isCastleKing ? 6 : 2;
            int rookDest = m.isCastleKing ? 5 : 3;
            board[r][m.fromCol] = '.';
            board[r][rookCol] = '.';
            board[r][kingDest] = kingCh;
            board[r][rookDest] = rookCh;
        } else {
            board[m.fromRow][m.fromCol] = '.';
            if (m.promotion != '\0') {
                board[m.toRow][m.toCol] = whiteTurn ? Character.toUpperCase(m.promotion) : Character.toLowerCase(m.promotion);
            } else {
                board[m.toRow][m.toCol] = piece;
            }
            if (m.isEnPassant) {
                int capRow = whiteTurn ? m.toRow + 1 : m.toRow - 1;
                board[capRow][m.toCol] = '.';
            }
        }

        // Update castling rights
        if (piece == 'K') { wk = false; wq = false; }
        if (piece == 'k') { bk = false; bq = false; }
        if ((m.fromRow == 7 && m.fromCol == wRookKCol) || (m.toRow == 7 && m.toCol == wRookKCol)) wk = false;
        if ((m.fromRow == 7 && m.fromCol == wRookQCol) || (m.toRow == 7 && m.toCol == wRookQCol)) wq = false;
        if ((m.fromRow == 0 && m.fromCol == bRookKCol) || (m.toRow == 0 && m.toCol == bRookKCol)) bk = false;
        if ((m.fromRow == 0 && m.fromCol == bRookQCol) || (m.toRow == 0 && m.toCol == bRookQCol)) bq = false;

        // En passant square
        if (Character.toLowerCase(piece) == 'p' && Math.abs(m.toRow - m.fromRow) == 2) {
            epRow = (m.fromRow + m.toRow) / 2;
            epCol = m.fromCol;
        } else {
            epRow = -1;
            epCol = -1;
        }

        if (Character.toLowerCase(piece) == 'p' || captured != '.' || m.isEnPassant) {
            halfMove = 0;
        } else {
            halfMove++;
        }

        if (!whiteTurn) fullMove++;
        whiteTurn = !whiteTurn;
    }

    private String formatSan(Move m) {
        if (m.isCastleKing) return "O-O";
        if (m.isCastleQueen) return "O-O-O";
        char piece = Character.toUpperCase(board[m.fromRow][m.fromCol]);
        boolean isCapture = board[m.toRow][m.toCol] != '.' || m.isEnPassant;
        StringBuilder sb = new StringBuilder();
        if (piece != 'P') {
            sb.append(piece);
        } else if (isCapture) {
            sb.append((char) ('a' + m.fromCol));
        }
        if (isCapture) sb.append('x');
        sb.append(sqName(m.toRow, m.toCol));
        if (m.promotion != '\0') {
            sb.append('=').append(Character.toUpperCase(m.promotion));
        }
        return sb.toString();
    }

    public boolean isKingInCheck(boolean whiteKing) {
        char target = whiteKing ? 'K' : 'k';
        int kr = -1, kc = -1;
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                if (board[r][c] == target) {
                    kr = r;
                    kc = c;
                    break;
                }
            }
        }
        if (kr < 0) return false;
        return isSquareAttacked(kr, kc, !whiteKing);
    }

    private boolean isSquareAttacked(int row, int col, boolean byWhite) {
        // Pawn attacks
        int pawnDir = byWhite ? 1 : -1;
        char pawn = byWhite ? 'P' : 'p';
        for (int dc : new int[]{-1, 1}) {
            int r = row + pawnDir, c = col + dc;
            if (r >= 0 && r < 8 && c >= 0 && c < 8 && board[r][c] == pawn) return true;
        }
        // Knight attacks
        char knight = byWhite ? 'N' : 'n';
        int[][] kMoves = {{-2,-1},{-2,1},{-1,-2},{-1,2},{1,-2},{1,2},{2,-1},{2,1}};
        for (int[] km : kMoves) {
            int r = row + km[0], c = col + km[1];
            if (r >= 0 && r < 8 && c >= 0 && c < 8 && board[r][c] == knight) return true;
        }
        // King attacks
        char king = byWhite ? 'K' : 'k';
        for (int dr = -1; dr <= 1; dr++) {
            for (int dc = -1; dc <= 1; dc++) {
                if (dr == 0 && dc == 0) continue;
                int r = row + dr, c = col + dc;
                if (r >= 0 && r < 8 && c >= 0 && c < 8 && board[r][c] == king) return true;
            }
        }
        // Orthogonal (Rook / Queen)
        char rook = byWhite ? 'R' : 'r';
        char queen = byWhite ? 'Q' : 'q';
        int[][] ortho = {{-1,0},{1,0},{0,-1},{0,1}};
        for (int[] d : ortho) {
            int r = row + d[0], c = col + d[1];
            while (r >= 0 && r < 8 && c >= 0 && c < 8) {
                char p = board[r][c];
                if (p != '.') {
                    if (p == rook || p == queen) return true;
                    break;
                }
                r += d[0];
                c += d[1];
            }
        }
        // Diagonal (Bishop / Queen)
        char bishop = byWhite ? 'B' : 'b';
        int[][] diag = {{-1,-1},{-1,1},{1,-1},{1,1}};
        for (int[] d : diag) {
            int r = row + d[0], c = col + d[1];
            while (r >= 0 && r < 8 && c >= 0 && c < 8) {
                char p = board[r][c];
                if (p != '.') {
                    if (p == bishop || p == queen) return true;
                    break;
                }
                r += d[0];
                c += d[1];
            }
        }
        return false;
    }

    private List<Move> generatePseudoMoves(boolean white) {
        List<Move> moves = new ArrayList<>();
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                char p = board[r][c];
                if (!isPieceOfColor(p, white)) continue;
                char type = Character.toLowerCase(p);
                if (type == 'p') addPawnMoves(moves, r, c, white);
                else if (type == 'n') addKnightMoves(moves, r, c, white);
                else if (type == 'b') addSlidingMoves(moves, r, c, white, new int[][]{{-1,-1},{-1,1},{1,-1},{1,1}});
                else if (type == 'r') addSlidingMoves(moves, r, c, white, new int[][]{{-1,0},{1,0},{0,-1},{0,1}});
                else if (type == 'q') addSlidingMoves(moves, r, c, white, new int[][]{{-1,-1},{-1,1},{1,-1},{1,1},{-1,0},{1,0},{0,-1},{0,1}});
                else if (type == 'k') addKingMoves(moves, r, c, white);
            }
        }
        return moves;
    }

    private void addPawnMoves(List<Move> moves, int r, int c, boolean white) {
        int dir = white ? -1 : 1;
        int startRow = white ? 6 : 1;
        int promoRow = white ? 0 : 7;

        int r1 = r + dir;
        if (r1 >= 0 && r1 < 8 && board[r1][c] == '.') {
            if (r1 == promoRow) {
                for (char pr : new char[]{'q', 'r', 'b', 'n'}) {
                    moves.add(new Move(r, c, r1, c, pr, false, false, false));
                }
            } else {
                moves.add(new Move(r, c, r1, c, '\0', false, false, false));
                int r2 = r + dir * 2;
                if (r == startRow && board[r2][c] == '.') {
                    moves.add(new Move(r, c, r2, c, '\0', false, false, false));
                }
            }
        }

        for (int dc : new int[]{-1, 1}) {
            int nc = c + dc;
            if (nc < 0 || nc >= 8 || r1 < 0 || r1 >= 8) continue;
            char target = board[r1][nc];
            if (target != '.' && isPieceOfColor(target, !white)) {
                if (r1 == promoRow) {
                    for (char pr : new char[]{'q', 'r', 'b', 'n'}) {
                        moves.add(new Move(r, c, r1, nc, pr, false, false, false));
                    }
                } else {
                    moves.add(new Move(r, c, r1, nc, '\0', false, false, false));
                }
            } else if (r1 == epRow && nc == epCol) {
                moves.add(new Move(r, c, r1, nc, '\0', false, false, true));
            }
        }
    }

    private void addKnightMoves(List<Move> moves, int r, int c, boolean white) {
        int[][] deltas = {{-2,-1},{-2,1},{-1,-2},{-1,2},{1,-2},{1,2},{2,-1},{2,1}};
        for (int[] d : deltas) {
            int nr = r + d[0], nc = c + d[1];
            if (nr >= 0 && nr < 8 && nc >= 0 && nc < 8) {
                char t = board[nr][nc];
                if (t == '.' || isPieceOfColor(t, !white)) {
                    moves.add(new Move(r, c, nr, nc, '\0', false, false, false));
                }
            }
        }
    }

    private void addSlidingMoves(List<Move> moves, int r, int c, boolean white, int[][] dirs) {
        for (int[] d : dirs) {
            int nr = r + d[0], nc = c + d[1];
            while (nr >= 0 && nr < 8 && nc >= 0 && nc < 8) {
                char t = board[nr][nc];
                if (t == '.') {
                    moves.add(new Move(r, c, nr, nc, '\0', false, false, false));
                } else {
                    if (isPieceOfColor(t, !white)) {
                        moves.add(new Move(r, c, nr, nc, '\0', false, false, false));
                    }
                    break;
                }
                nr += d[0];
                nc += d[1];
            }
        }
    }

    private void addKingMoves(List<Move> moves, int r, int c, boolean white) {
        for (int dr = -1; dr <= 1; dr++) {
            for (int dc = -1; dc <= 1; dc++) {
                if (dr == 0 && dc == 0) continue;
                int nr = r + dr, nc = c + dc;
                if (nr >= 0 && nr < 8 && nc >= 0 && nc < 8) {
                    char t = board[nr][nc];
                    if (t == '.' || isPieceOfColor(t, !white)) {
                        moves.add(new Move(r, c, nr, nc, '\0', false, false, false));
                    }
                }
            }
        }

        // Castling (Standard & Chess960)
        int homeRow = white ? 7 : 0;
        if (r == homeRow && !isSquareAttacked(homeRow, c, !white)) {
            boolean canK = white ? wk : bk;
            boolean canQ = white ? wq : bq;
            int rookK = white ? wRookKCol : bRookKCol;
            int rookQ = white ? wRookQCol : bRookQCol;
            char rookCh = white ? 'R' : 'r';

            if (canK && board[homeRow][rookK] == rookCh && canCastlePath(homeRow, c, 6, rookK, 5, white)) {
                moves.add(new Move(homeRow, c, homeRow, 6, '\0', true, false, false));
            }
            if (canQ && board[homeRow][rookQ] == rookCh && canCastlePath(homeRow, c, 2, rookQ, 3, white)) {
                moves.add(new Move(homeRow, c, homeRow, 2, '\0', false, true, false));
            }
        }
    }

    private boolean canCastlePath(int row, int kingCol, int kingDest, int rookCol, int rookDest, boolean white) {
        int minCol = Math.min(Math.min(kingCol, kingDest), Math.min(rookCol, rookDest));
        int maxCol = Math.max(Math.max(kingCol, kingDest), Math.max(rookCol, rookDest));
        for (int col = minCol; col <= maxCol; col++) {
            if (col == kingCol || col == rookCol) continue;
            if (board[row][col] != '.') return false;
        }
        int step = kingDest >= kingCol ? 1 : -1;
        for (int col = kingCol; ; col += step) {
            if (isSquareAttacked(row, col, !white)) return false;
            if (col == kingDest) break;
        }
        return true;
    }

    /**
     * Synchronizes this ChessGame to a full 8x8 detected board.
     * Returns: 0 = unchanged, 1 = advanced by 1 legal move, 2 = full position sync (mid-game or missed moves).
     */
    public int applyDetectedBoard(char[][] detected) {
        if (detected == null) return 0;
        if (boardsEqual(this.board, detected)) return 0;

        // 1. Check if a single legal move from current position produces `detected`
        for (Move m : getLegalMoves()) {
            StateSnapshot snap = captureSnapshot();
            applyMoveRaw(m);
            boolean match = boardsEqual(this.board, detected);
            restoreSnapshot(snap);
            if (match) {
                makeMove(m);
                return 1;
            }
        }

        // 2. Otherwise, mid-game or missed moves: sync full board directly
        // Infer who moved if only one color's pieces changed
        boolean whiteChanged = false, blackChanged = false;
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                char a = this.board[r][c];
                char b = detected[r][c];
                if (a != b) {
                    if (isWhitePiece(a) || isWhitePiece(b)) whiteChanged = true;
                    if ((a != '.' && !isWhitePiece(a)) || (b != '.' && !isWhitePiece(b))) blackChanged = true;
                }
            }
        }
        boolean nextTurn = whiteTurn;
        if (whiteChanged && !blackChanged) nextTurn = false;
        else if (blackChanged && !whiteChanged) nextTurn = true;
        else if (buildPlacement(detected).equals("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR")) {
            nextTurn = true;
        }

        for (int r = 0; r < 8; r++) {
            System.arraycopy(detected[r], 0, this.board[r], 0, 8);
        }
        this.whiteTurn = nextTurn;
        this.wk = (board[7][4] == 'K' && board[7][7] == 'R');
        this.wq = (board[7][4] == 'K' && board[7][0] == 'R');
        this.bk = (board[0][4] == 'k' && board[0][7] == 'r');
        this.bq = (board[0][4] == 'k' && board[0][0] == 'r');
        this.epRow = -1;
        this.epCol = -1;
        this.history.clear();
        this.sanHistory.clear();
        this.readableHistory.clear();
        this.lastMove = null;
        return 2;
    }

    private static String buildPlacement(char[][] b) {
        StringBuilder sb = new StringBuilder();
        for (int r = 0; r < 8; r++) {
            int empty = 0;
            for (int c = 0; c < 8; c++) {
                char ch = b[r][c];
                if (ch == '.' || ch == 0) {
                    empty++;
                } else {
                    if (empty > 0) { sb.append(empty); empty = 0; }
                    sb.append(ch);
                }
            }
            if (empty > 0) sb.append(empty);
            if (r < 7) sb.append('/');
        }
        return sb.toString();
    }

    private static boolean boardsEqual(char[][] a, char[][] b) {
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                if (a[r][c] != b[r][c]) return false;
            }
        }
        return true;
    }

    public boolean[][] getAttackedSquares(boolean byWhite) {
        boolean[][] att = new boolean[8][8];
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                att[r][c] = isSquareAttacked(r, c, byWhite);
            }
        }
        return att;
    }

    public boolean isCheckmate() {
        return getLegalMoves().isEmpty() && isKingInCheck(whiteTurn);
    }

    public boolean isStalemate() {
        return getLegalMoves().isEmpty() && !isKingInCheck(whiteTurn);
    }

    public boolean isInsufficientMaterial() {
        int minors = 0;
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                char p = Character.toUpperCase(board[r][c]);
                if (p == 'P' || p == 'R' || p == 'Q') return false;
                if (p == 'B' || p == 'N') minors++;
            }
        }
        return minors <= 1;
    }

    public boolean isGameOver() {
        return getLegalMoves().isEmpty() || isInsufficientMaterial() || halfMove >= 100 || isThreefoldRepetition();
    }

    public String getGameResult() {
        if (isCheckmate()) return whiteTurn ? "0-1" : "1-0";
        if (isStalemate() || isInsufficientMaterial() || halfMove >= 100 || isThreefoldRepetition()) return "1/2-1/2";
        return "*";
    }

    public String getGameStatusText() {
        if (isCheckmate()) return whiteTurn ? "Checkmate · Black wins (0-1)" : "Checkmate · White wins (1-0)";
        if (isStalemate()) return "Draw · Stalemate (1/2-1/2)";
        if (isInsufficientMaterial()) return "Draw · Insufficient material";
        if (isThreefoldRepetition()) return "Draw · Threefold repetition";
        if (halfMove >= 100) return "Draw · 50-move rule";
        if (isKingInCheck(whiteTurn)) return (whiteTurn ? "White" : "Black") + " is in check";
        return (whiteTurn ? "White" : "Black") + " to move";
    }

    public String uciToSan(String uci) {
        if (uci == null || uci.length() < 4) return uci == null ? "" : uci;
        for (Move m : getLegalMoves()) {
            if (m.toUci().equalsIgnoreCase(uci)) {
                StateSnapshot snap = captureSnapshot();
                makeMove(m);
                List<String> h = sanHistory;
                String san = h.isEmpty() ? uci : h.get(h.size() - 1);
                restoreSnapshot(snap);
                return san;
            }
        }
        return uci;
    }

    public static List<String> splitPgnGames(String multiPgn) {
        List<String> games = new ArrayList<>();
        if (multiPgn == null || multiPgn.trim().isEmpty()) return games;
        StringBuilder cur = new StringBuilder();
        boolean seenMoves = false;
        for (String line : multiPgn.split("\\r?\\n")) {
            String t = line.trim();
            boolean isHeaderStart = t.startsWith("[Event ") || (t.startsWith("[") && t.endsWith("\"]") && !t.startsWith("[%"));
            if (seenMoves && cur.length() > 0 && (t.startsWith("[Event ") || (isHeaderStart && !t.startsWith("[FEN ")))) {
                games.add(cur.toString().trim());
                cur.setLength(0);
                seenMoves = false;
            }
            if (!t.isEmpty() && !t.startsWith("[")) {
                seenMoves = true;
            }
            cur.append(line).append('\n');
        }
        if (cur.toString().trim().length() > 0) {
            games.add(cur.toString().trim());
        }
        return games;
    }

    public boolean loadPgn(String pgn) {
        if (pgn == null || pgn.trim().isEmpty()) return false;
        pgn = pgn.replace("\uFEFF", "");
        reset();
        StringBuilder body = new StringBuilder();
        String fenHeader = null;
        for (String line : pgn.split("\\r?\\n")) {
            String t = line.trim();
            if (t.startsWith("[")) {
                if (t.startsWith("[Event \"") && t.endsWith("\"]")) headerEvent = t.substring(8, t.length() - 2);
                else if (t.startsWith("[White \"") && t.endsWith("\"]")) headerWhite = t.substring(8, t.length() - 2);
                else if (t.startsWith("[Black \"") && t.endsWith("\"]")) headerBlack = t.substring(8, t.length() - 2);
                else if (t.startsWith("[WhiteElo \"") && t.endsWith("\"]")) headerWhiteElo = t.substring(11, t.length() - 2);
                else if (t.startsWith("[BlackElo \"") && t.endsWith("\"]")) headerBlackElo = t.substring(11, t.length() - 2);
                else if (t.startsWith("[Result \"") && t.endsWith("\"]")) headerResult = t.substring(9, t.length() - 2);
                else if (t.startsWith("[FEN \"") && t.endsWith("\"]")) fenHeader = t.substring(6, t.length() - 2);
                continue;
            }
            body.append('\n').append(t);
        }
        if (fenHeader != null) {
            this.initialFen = fenHeader;
            loadFen(fenHeader);
        }
        String raw = body.toString()
                .replaceAll(";[^\\r\\n]*", " ")
                .replaceAll("\\{[^}]*\\}", " ");
        StringBuilder clean = new StringBuilder();
        int parenDepth = 0;
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (ch == '(') { parenDepth++; continue; }
            if (ch == ')') { if (parenDepth > 0) parenDepth--; continue; }
            if (parenDepth == 0) clean.append(ch);
        }
        int count = 0;
        for (String tok : clean.toString().trim().split("\\s+")) {
            if (tok.isEmpty()) continue;
            if (tok.matches("\\d+\\.+") || tok.startsWith("$") || "...".equals(tok)
                    || "..".equals(tok) || "e.p.".equalsIgnoreCase(tok)) continue;
            if ("1-0".equals(tok) || "0-1".equals(tok) || "1/2-1/2".equals(tok) || "*".equals(tok)) {
                if ("*".equals(headerResult)) headerResult = tok;
                break;
            }
            String san = tok.replaceFirst("^\\d+\\.+", "")
                    .replace("e.p.", "")
                    .replace('\u2013', '-')
                    .replace('\u2014', '-');
            if (san.isEmpty()) continue;
            if (makeSanMove(san)) {
                count++;
            } else if (makeUciMove(san)) {
                count++;
            } else {
                break;
            }
        }
        return count > 0 || fenHeader != null;
    }

    public boolean makeSanMove(String sanInput) {
        if (sanInput == null || sanInput.isEmpty()) return false;
        String san = sanInput.replace("+", "").replace("#", "").replace("!", "").replace("?", "")
                .replace('\u2013', '-').replace('\u2014', '-').trim();
        if (san.equals("O-O") || san.equals("0-0")) {
            for (Move m : getLegalMoves()) if (m.isCastleKing) return makeMove(m);
            return false;
        }
        if (san.equals("O-O-O") || san.equals("0-0-0")) {
            for (Move m : getLegalMoves()) if (m.isCastleQueen) return makeMove(m);
            return false;
        }
        char promo = '\0';
        int eq = san.indexOf('=');
        if (eq >= 0 && eq + 1 < san.length()) {
            promo = Character.toLowerCase(san.charAt(eq + 1));
            san = san.substring(0, eq);
        } else if (san.length() >= 3 && "QRBN".indexOf(san.charAt(san.length() - 1)) >= 0) {
            promo = Character.toLowerCase(san.charAt(san.length() - 1));
            san = san.substring(0, san.length() - 1);
        }
        char pieceType = 'P';
        if (!san.isEmpty() && Character.isUpperCase(san.charAt(0)) && "KQRBN".indexOf(san.charAt(0)) >= 0) {
            pieceType = san.charAt(0);
            san = san.substring(1);
        }
        san = san.replace("x", "");
        if (san.length() < 2) return false;
        String destStr = san.substring(san.length() - 2);
        int[] dest = parseSq(destStr);
        if (dest == null) return false;
        String disambig = san.substring(0, san.length() - 2);
        int reqFile = -1, reqRank = -1;
        for (int i = 0; i < disambig.length(); i++) {
            char d = disambig.charAt(i);
            if (d >= 'a' && d <= 'h') reqFile = d - 'a';
            else if (d >= '1' && d <= '8') reqRank = '8' - d;
        }
        for (Move m : getLegalMoves()) {
            if (m.toRow != dest[0] || m.toCol != dest[1]) continue;
            char p = Character.toUpperCase(board[m.fromRow][m.fromCol]);
            if (p != pieceType) continue;
            if (reqFile >= 0 && m.fromCol != reqFile) continue;
            if (reqRank >= 0 && m.fromRow != reqRank) continue;
            if (promo != '\0' && m.promotion != promo) continue;
            if (promo == '\0' && m.promotion != '\0' && m.promotion != 'q') continue;
            return makeMove(m);
        }
        return false;
    }

    public String toPgn(String event, String white, String black) {
        String ev = (event != null && !event.isEmpty()) ? event : headerEvent;
        String wh = (white != null && !white.isEmpty()) ? white : headerWhite;
        String bl = (black != null && !black.isEmpty()) ? black : headerBlack;
        StringBuilder sb = new StringBuilder();
        sb.append("[Event \"").append(ev).append("\"]\n");
        sb.append("[White \"").append(wh).append("\"]\n");
        sb.append("[Black \"").append(bl).append("\"]\n");
        if (chess960) sb.append("[Variant \"Chess960\"]\n");
        String res = getGameResult();
        sb.append("[Result \"").append(res).append("\"]\n\n");
        for (int i = 0; i < sanHistory.size(); i++) {
            if (i % 2 == 0) {
                sb.append((i / 2) + 1).append(". ");
            }
            sb.append(sanHistory.get(i)).append(' ');
            String c = getMoveComment(i);
            if (!c.isEmpty()) {
                sb.append("{").append(c.replace("}", "")).append("} ");
            }
        }
        sb.append(res);
        return sb.toString().trim();
    }
}
