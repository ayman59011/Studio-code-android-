package javax.lang.model.type;

import java.lang.annotation.Annotation;
import java.util.List;
import javax.lang.model.AnnotatedConstruct;
import javax.lang.model.element.AnnotationMirror;

public interface TypeMirror extends AnnotatedConstruct {
    TypeKind getKind();

    @Override
    boolean equals(Object obj);

    @Override
    int hashCode();

    @Override
    String toString();

    <R, P> R accept(TypeVisitor<R, P> v, P p);

    @Override
    List<? extends AnnotationMirror> getAnnotationMirrors();

    @Override
    <A extends Annotation> A getAnnotation(Class<A> annotationType);

    @Override
    <A extends Annotation> A[] getAnnotationsByType(Class<A> annotationType);
}
