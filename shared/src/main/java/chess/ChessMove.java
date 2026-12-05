package chess;

import java.util.Objects;

/**
 * Represents moving a chess piece on a chessboard
 * <p>
 * Note: You can add to this class, but you may not alter
 * signature of the existing methods.
 */
public class ChessMove {
    ChessPosition start;
    ChessPosition end;
    ChessPiece.PieceType promoPiece;

    public ChessMove(ChessPosition startPosition, ChessPosition endPosition,
                     ChessPiece.PieceType promotionPiece) {
        start = startPosition;
        end = endPosition;
        promoPiece = promotionPiece;
    }

    @Override
    public String toString() {
        String startCol = String.valueOf(start.colPosition);
        String endCol = String.valueOf(end.colPosition);
        switch (startCol) {
            case "1" -> {startCol = "a";}
            case "2" -> {startCol = "b";}
            case "3" -> {startCol = "c";}
            case "4" -> {startCol = "d";}
            case "5" -> {startCol = "e";}
            case "6" -> {startCol = "f";}
            case "7" -> {startCol = "g";}
            case "8" -> {startCol = "h";}
            default -> startCol = "0";
        }
        switch (endCol) {
            case "1" -> {endCol = "a";}
            case "2" -> {endCol = "b";}
            case "3" -> {endCol = "c";}
            case "4" -> {endCol = "d";}
            case "5" -> {endCol = "e";}
            case "6" -> {endCol = "f";}
            case "7" -> {endCol = "g";}
            case "8" -> {endCol = "h";}
            default -> endCol = "0";
        }

        return startCol + start.rowPosition + " => " + endCol + end.rowPosition;
    }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        ChessMove chessMove = (ChessMove) o;
        return Objects.equals(start, chessMove.start) && Objects.equals(end, chessMove.end) && promoPiece == chessMove.promoPiece;
    }

    @Override
    public int hashCode() {
        return Objects.hash(start, end, promoPiece);
    }

    /**
     * @return ChessPosition of starting location
     */
    public ChessPosition getStartPosition() {
        return start;
    }

    /**
     * @return ChessPosition of ending location
     */
    public ChessPosition getEndPosition() {
        return end;
    }

    /**
     * Gets the type of piece to promote a pawn to if pawn promotion is part of this
     * chess move
     *
     * @return Type of piece to promote a pawn to, or null if no promotion
     */
    public ChessPiece.PieceType getPromotionPiece() {
        return promoPiece;
    }
}
