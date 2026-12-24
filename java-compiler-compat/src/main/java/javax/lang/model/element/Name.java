package javax.lang.model.element;

public interface Name extends CharSequence {
    @Override
    boolean equals(Object obj);

    @Override
    int hashCode();

    boolean contentEquals(CharSequence cs);
}
