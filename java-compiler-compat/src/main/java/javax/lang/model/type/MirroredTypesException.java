package javax.lang.model.type;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MirroredTypesException extends RuntimeException {
    private static final long serialVersionUID = 269L;

    transient List<? extends TypeMirror> types;

    MirroredTypesException(String message, TypeMirror type) {
        super(message);
        List<TypeMirror> tmp = new ArrayList<TypeMirror>(1);
        tmp.add(type);
        this.types = Collections.unmodifiableList(tmp);
    }

    public MirroredTypesException(List<? extends TypeMirror> types) {
        super("Attempt to access Class objects for TypeMirrors " + (types != null ? types.toString() : "null"));
        if (types == null) {
            this.types = null;
        } else {
            this.types = Collections.unmodifiableList(new ArrayList<TypeMirror>(types));
        }
    }

    public List<? extends TypeMirror> getTypeMirrors() {
        return types;
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        types = null;
    }
}
