package javax.tools;

import java.util.Objects;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.NestingKind;

public interface JavaFileObject extends FileObject {
    Kind getKind();

    boolean isNameCompatible(String simpleName, Kind kind);

    NestingKind getNestingKind();

    Modifier getAccessLevel();

    enum Kind {
        SOURCE(".java"),
        CLASS(".class"),
        HTML(".html"),
        OTHER("");

        public final String extension;

        Kind(String extension) {
            Objects.requireNonNull(extension);
            this.extension = extension;
        }
    }
}
