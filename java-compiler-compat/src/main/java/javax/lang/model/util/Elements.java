package javax.lang.model.util;

import java.io.Writer;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.lang.model.AnnotatedConstruct;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.AnnotationValue;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.ModuleElement;
import javax.lang.model.element.Name;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.RecordComponentElement;
import javax.lang.model.element.TypeElement;

public interface Elements {
    PackageElement getPackageElement(CharSequence name);

    default Set<? extends PackageElement> getAllPackageElements(CharSequence name) {
        PackageElement pkg = getPackageElement(name);
        return pkg == null ? Collections.<PackageElement>emptySet() : Collections.singleton(pkg);
    }

    TypeElement getTypeElement(CharSequence name);

    default Set<? extends TypeElement> getAllTypeElements(CharSequence name) {
        TypeElement type = getTypeElement(name);
        return type == null ? Collections.<TypeElement>emptySet() : Collections.singleton(type);
    }

    default ModuleElement getModuleElement(CharSequence name) {
        return null;
    }

    default Set<? extends ModuleElement> getAllModuleElements() {
        return Collections.emptySet();
    }

    Map<? extends ExecutableElement, ? extends AnnotationValue> getElementValuesWithDefaults(AnnotationMirror a);

    String getDocComment(Element e);

    boolean isDeprecated(Element e);

    default Origin getOrigin(Element e) {
        return Origin.EXPLICIT;
    }

    default Origin getOrigin(AnnotatedConstruct c, AnnotationMirror a) {
        return Origin.EXPLICIT;
    }

    default Origin getOrigin(ModuleElement m, ModuleElement.Directive directive) {
        return Origin.EXPLICIT;
    }

    default boolean isBridge(ExecutableElement e) {
        return false;
    }

    Name getBinaryName(TypeElement type);

    PackageElement getPackageOf(Element e);

    default ModuleElement getModuleOf(Element e) {
        return null;
    }

    List<? extends Element> getAllMembers(TypeElement type);

    List<? extends AnnotationMirror> getAllAnnotationMirrors(Element e);

    boolean hides(Element hider, Element hidden);

    boolean overrides(ExecutableElement overrider, ExecutableElement overridden, TypeElement type);

    String getConstantExpression(Object value);

    void printElements(Writer w, Element... elements);

    Name getName(CharSequence cs);

    boolean isFunctionalInterface(TypeElement type);

    default boolean isAutomaticModule(ModuleElement module) {
        return false;
    }

    default RecordComponentElement recordComponentFor(ExecutableElement accessor) {
        return null;
    }

    enum Origin {
        EXPLICIT,
        MANDATED,
        SYNTHETIC;

        public boolean isDeclared() {
            return this != SYNTHETIC;
        }
    }
}
