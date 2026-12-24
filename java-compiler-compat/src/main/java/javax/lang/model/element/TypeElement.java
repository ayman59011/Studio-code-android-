package javax.lang.model.element;

import java.util.Collections;
import java.util.List;
import javax.lang.model.type.TypeMirror;

public interface TypeElement extends Element, Parameterizable, QualifiedNameable {
    @Override
    TypeMirror asType();

    @Override
    List<? extends Element> getEnclosedElements();

    NestingKind getNestingKind();

    @Override
    Name getQualifiedName();

    @Override
    Name getSimpleName();

    TypeMirror getSuperclass();

    List<? extends TypeMirror> getInterfaces();

    @Override
    List<? extends TypeParameterElement> getTypeParameters();

    default List<? extends RecordComponentElement> getRecordComponents() {
        return Collections.emptyList();
    }

    default List<? extends TypeMirror> getPermittedSubclasses() {
        return Collections.emptyList();
    }

    @Override
    Element getEnclosingElement();
}
