package javax.tools;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public interface StandardJavaFileManager extends JavaFileManager {
    @Override
    boolean isSameFile(FileObject a, FileObject b);

    Iterable<? extends JavaFileObject> getJavaFileObjectsFromFiles(Iterable<? extends File> files);

    Iterable<? extends JavaFileObject> getJavaFileObjects(File... files);

    Iterable<? extends JavaFileObject> getJavaFileObjectsFromStrings(Iterable<String> names);

    Iterable<? extends JavaFileObject> getJavaFileObjects(String... names);

    void setLocation(Location location, Iterable<? extends File> files) throws IOException;

    Iterable<? extends File> getLocation(Location location);

    default Iterable<? extends JavaFileObject> getJavaFileObjectsFromPaths(Iterable<? extends Path> paths) {
        List<File> files = new ArrayList<File>();
        for (Path path : paths) {
            files.add(path.toFile());
        }
        return getJavaFileObjectsFromFiles(files);
    }

    default Iterable<? extends JavaFileObject> getJavaFileObjects(Path... paths) {
        List<Path> list = new ArrayList<Path>(paths.length);
        for (Path path : paths) {
            list.add(path);
        }
        return getJavaFileObjectsFromPaths(list);
    }

    default void setLocationFromPaths(Location location, Collection<? extends Path> paths) throws IOException {
        if (paths == null) {
            setLocation(location, null);
            return;
        }
        List<File> files = new ArrayList<File>(paths.size());
        for (Path path : paths) {
            files.add(path.toFile());
        }
        setLocation(location, files);
    }

    default void setLocationForModule(Location location, String moduleName, Collection<? extends Path> paths)
            throws IOException {
        throw new UnsupportedOperationException();
    }

    default Iterable<? extends Path> getLocationAsPaths(Location location) {
        Iterable<? extends File> files = getLocation(location);
        if (files == null) {
            return null;
        }
        List<Path> paths = new ArrayList<Path>();
        for (File file : files) {
            paths.add(file.toPath());
        }
        return paths;
    }

    default Path asPath(FileObject file) {
        throw new UnsupportedOperationException();
    }

    default void setPathFactory(PathFactory f) {
    }

    interface PathFactory {
        Path getPath(String first, String... more);
    }
}
