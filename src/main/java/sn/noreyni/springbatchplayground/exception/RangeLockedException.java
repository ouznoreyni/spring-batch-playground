package sn.noreyni.springbatchplayground.exception;

public class RangeLockedException extends RuntimeException {
    public RangeLockedException(String message) {
        super(message);
    }
}
