package javax.lang.model.type;

import java.io.IOException;
import java.io.ObjectInputStream;

public class MirroredTypeException extends RuntimeException {
    private static final long serialVersionUID = 269L;

    private transient TypeMirror type;

    public MirroredTypeException(TypeMirror type) {
        super("Attempt to access Class object for TypeMirror " + (type != null ? type.toString() : "null"));
        this.type = type;
    }

    public TypeMirror getTypeMirror() {
        return type;
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        type = null;
    }
}
