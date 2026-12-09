package io.xpatch.fileprovider;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract.Document;
import android.provider.DocumentsContract.Root;
import android.provider.DocumentsProvider;
import android.system.ErrnoException;
import android.system.Os;
import android.system.StructStat;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.Locale;

public final class XpFilesProvider extends DocumentsProvider {

    public static final String COLUMN_EXTRAS = "mt_extras";
    public static final String COLUMN_PATH = "mt_path";
    public static final String METHOD_TOUCH = "mt:setLastModified";
    public static final String METHOD_CHMOD = "mt:setPermissions";
    public static final String METHOD_LINK = "mt:createSymlink";

    private static final String AREA_DATA = "data";
    private static final String AREA_EXTERNAL = "android_data";
    private static final String AREA_OBB = "android_obb";
    private static final String AREA_DE = "user_de_data";
    private static final String USER_DIR = "/data/user/";
    private static final String DE_DIR = "/data/user_de/";

    private static final String[] ROOT_COLUMNS = {
            Root.COLUMN_ROOT_ID, Root.COLUMN_MIME_TYPES, Root.COLUMN_FLAGS,
            Root.COLUMN_ICON, Root.COLUMN_TITLE, Root.COLUMN_SUMMARY, Root.COLUMN_DOCUMENT_ID,
    };
    private static final String[] DOCUMENT_COLUMNS = {
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_MIME_TYPE,
            Document.COLUMN_DISPLAY_NAME, Document.COLUMN_LAST_MODIFIED,
            Document.COLUMN_FLAGS, Document.COLUMN_SIZE, COLUMN_EXTRAS,
    };

    private String owner;
    private File dataHome;
    private File deHome;
    private File externalHome;
    private File obbHome;

    @Override
    public void attachInfo(Context context, ProviderInfo info) {
        super.attachInfo(context, info);
        owner = context.getPackageName();
        dataHome = context.getFilesDir().getParentFile();
        String raw = dataHome.getPath();
        if (raw.startsWith(USER_DIR)) {
            deHome = new File(DE_DIR + raw.substring(USER_DIR.length()));
        }
        File external = context.getExternalFilesDir(null);
        if (external != null) {
            externalHome = external.getParentFile();
        }
        obbHome = context.getObbDir();
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    private File area(String type) {
        if (AREA_DATA.equalsIgnoreCase(type)) return dataHome;
        if (AREA_EXTERNAL.equalsIgnoreCase(type)) return externalHome;
        if (AREA_OBB.equalsIgnoreCase(type)) return obbHome;
        if (AREA_DE.equalsIgnoreCase(type)) return deHome;
        return null;
    }

    private String typeOf(File file) {
        if (dataHome != null && dataHome.equals(file)) return AREA_DATA;
        if (externalHome != null && externalHome.equals(file)) return AREA_EXTERNAL;
        if (obbHome != null && obbHome.equals(file)) return AREA_OBB;
        if (deHome != null && deHome.equals(file)) return AREA_DE;
        return null;
    }

    private File locate(String documentId, boolean mustExist) throws FileNotFoundException {
        if (documentId == null || !documentId.startsWith(owner)) {
            throw new FileNotFoundException("Bad document: " + documentId);
        }
        String tail = documentId.substring(owner.length());
        while (tail.startsWith("/")) {
            tail = tail.substring(1);
        }
        if (tail.isEmpty()) {
            return null;
        }
        int cut = tail.indexOf('/');
        String type = cut < 0 ? tail : tail.substring(0, cut);
        String relative = cut < 0 ? "" : tail.substring(cut + 1);
        File base = area(type);
        if (base == null) {
            throw new FileNotFoundException("Unknown area: " + type);
        }
        File target = relative.isEmpty() ? base : new File(base, relative);
        if (mustExist) {
            try {
                Os.lstat(target.getPath());
            } catch (Exception error) {
                throw new FileNotFoundException("Missing: " + documentId);
            }
        }
        return target;
    }

    private static String childId(String parent, String name) {
        return parent.endsWith("/") ? parent + name : parent + "/" + name;
    }

    @Override
    public Cursor queryRoots(String[] projection) {
        Context context = getContext();
        ApplicationInfo app = context.getApplicationInfo();
        MatrixCursor rows = new MatrixCursor(projection != null ? projection : ROOT_COLUMNS);
        MatrixCursor.RowBuilder row = rows.newRow();
        row.add(Root.COLUMN_ROOT_ID, owner);
        row.add(Root.COLUMN_DOCUMENT_ID, owner);
        row.add(Root.COLUMN_SUMMARY, owner);
        row.add(Root.COLUMN_FLAGS, Root.FLAG_SUPPORTS_CREATE | Root.FLAG_SUPPORTS_IS_CHILD);
        row.add(Root.COLUMN_TITLE, app.loadLabel(context.getPackageManager()).toString());
        row.add(Root.COLUMN_MIME_TYPES, "*/*");
        row.add(Root.COLUMN_ICON, app.icon);
        return rows;
    }

    @Override
    public Cursor queryDocument(String documentId, String[] projection) throws FileNotFoundException {
        MatrixCursor rows = new MatrixCursor(projection != null ? projection : DOCUMENT_COLUMNS);
        emit(rows, documentId, locate(documentId, true));
        return rows;
    }

    @Override
    public Cursor queryChildDocuments(String parentDocumentId, String[] projection, String sortOrder)
            throws FileNotFoundException {
        String parent = parentDocumentId.endsWith("/")
                ? parentDocumentId.substring(0, parentDocumentId.length() - 1) : parentDocumentId;
        MatrixCursor rows = new MatrixCursor(projection != null ? projection : DOCUMENT_COLUMNS);
        File directory = locate(parent, true);
        if (directory == null) {
            emit(rows, childId(parent, AREA_DATA), dataHome);
            emitArea(rows, parent, AREA_EXTERNAL, externalHome);
            emitArea(rows, parent, AREA_OBB, obbHome);
            emitArea(rows, parent, AREA_DE, deHome);
        } else {
            File[] children = directory.listFiles();
            if (children != null) {
                for (File child : children) {
                    emit(rows, childId(parent, child.getName()), child);
                }
            }
        }
        return rows;
    }

    private void emitArea(MatrixCursor rows, String parent, String type, File dir)
            throws FileNotFoundException {
        if (dir != null && dir.exists()) {
            emit(rows, childId(parent, type), dir);
        }
    }

    @Override
    public ParcelFileDescriptor openDocument(String documentId, String mode, CancellationSignal signal)
            throws FileNotFoundException {
        File file = locate(documentId, false);
        if (file == null) {
            throw new FileNotFoundException(documentId);
        }
        return ParcelFileDescriptor.open(file, flagsFor(mode));
    }

    private static int flagsFor(String mode) {
        if ("r".equals(mode)) {
            return ParcelFileDescriptor.MODE_READ_ONLY;
        }
        if ("w".equals(mode) || "wt".equals(mode)) {
            return ParcelFileDescriptor.MODE_WRITE_ONLY
                    | ParcelFileDescriptor.MODE_CREATE | ParcelFileDescriptor.MODE_TRUNCATE;
        }
        if ("wa".equals(mode)) {
            return ParcelFileDescriptor.MODE_WRITE_ONLY
                    | ParcelFileDescriptor.MODE_CREATE | ParcelFileDescriptor.MODE_APPEND;
        }
        if ("rw".equals(mode)) {
            return ParcelFileDescriptor.MODE_READ_WRITE | ParcelFileDescriptor.MODE_CREATE;
        }
        if ("rwt".equals(mode)) {
            return ParcelFileDescriptor.MODE_READ_WRITE
                    | ParcelFileDescriptor.MODE_CREATE | ParcelFileDescriptor.MODE_TRUNCATE;
        }
        throw new IllegalArgumentException("Unsupported mode: " + mode);
    }

    @Override
    public String createDocument(String parentDocumentId, String mimeType, String displayName)
            throws FileNotFoundException {
        File directory = locate(parentDocumentId, true);
        if (directory == null) {
            throw new FileNotFoundException(parentDocumentId);
        }
        File created = new File(directory, displayName);
        int suffix = 2;
        while (created.exists()) {
            created = new File(directory, displayName + " (" + suffix++ + ")");
        }
        boolean ok;
        try {
            ok = Document.MIME_TYPE_DIR.equals(mimeType) ? created.mkdir() : created.createNewFile();
        } catch (IOException error) {
            throw new FileNotFoundException(error.getMessage());
        }
        if (!ok) {
            throw new FileNotFoundException("Cannot create " + created);
        }
        return childId(parentDocumentId, created.getName());
    }

    @Override
    public void deleteDocument(String documentId) throws FileNotFoundException {
        File file = locate(documentId, true);
        if (file == null || !wipe(file)) {
            throw new FileNotFoundException(documentId);
        }
    }

    private static boolean wipe(File node) {
        if (node.isDirectory() && !isLink(node)) {
            File[] children = node.listFiles();
            if (children != null) {
                for (File child : children) {
                    if (!wipe(child)) {
                        return false;
                    }
                }
            }
        }
        return node.delete();
    }

    private static boolean isLink(File file) {
        try {
            StructStat stat = Os.lstat(file.getPath());
            return (stat.st_mode & 0170000) == 0120000;
        } catch (ErrnoException error) {
            return false;
        }
    }

    @Override
    public void removeDocument(String documentId, String parentDocumentId) throws FileNotFoundException {
        deleteDocument(documentId);
    }

    @Override
    public String renameDocument(String documentId, String displayName) throws FileNotFoundException {
        File file = locate(documentId, true);
        if (file == null) {
            throw new FileNotFoundException(documentId);
        }
        File target = new File(file.getParentFile(), displayName);
        if (!file.renameTo(target)) {
            throw new FileNotFoundException("Cannot rename " + documentId);
        }
        int cut = documentId.lastIndexOf('/', documentId.length() - 2);
        return documentId.substring(0, cut) + "/" + displayName;
    }

    @Override
    public String moveDocument(String sourceDocumentId, String sourceParentDocumentId,
                               String targetParentDocumentId) throws FileNotFoundException {
        File source = locate(sourceDocumentId, true);
        File destination = locate(targetParentDocumentId, true);
        if (source == null || destination == null) {
            throw new FileNotFoundException("Bad move source or target");
        }
        File target = new File(destination, source.getName());
        if (target.exists() || !source.renameTo(target)) {
            throw new FileNotFoundException("Cannot move " + sourceDocumentId);
        }
        return childId(targetParentDocumentId, target.getName());
    }

    @Override
    public String getDocumentType(String documentId) throws FileNotFoundException {
        File file = locate(documentId, true);
        return file == null ? Document.MIME_TYPE_DIR : mimeOf(file);
    }

    @Override
    public boolean isChildDocument(String parentDocumentId, String documentId) {
        return documentId != null && documentId.startsWith(parentDocumentId);
    }

    private static String mimeOf(File file) {
        if (file.isDirectory()) {
            return Document.MIME_TYPE_DIR;
        }
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        if (dot >= 0) {
            String extension = name.substring(dot + 1).toLowerCase(Locale.ROOT);
            String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension);
            if (mime != null) {
                return mime;
            }
        }
        return "application/octet-stream";
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        Bundle base = super.call(method, arg, extras);
        if (base != null) {
            return base;
        }
        if (method == null || !method.startsWith("mt:") || extras == null) {
            return null;
        }
        Bundle out = new Bundle();
        try {
            Uri uri = extras.getParcelable("uri");
            if (uri == null) {
                throw new IllegalArgumentException("uri missing");
            }
            java.util.List<String> segments = uri.getPathSegments();
            String documentId = segments.size() >= 4 ? segments.get(3) : segments.get(1);
            File file = locate(documentId, !METHOD_LINK.equals(method));
            if (file == null) {
                out.putBoolean("result", false);
                return out;
            }
            if (METHOD_TOUCH.equals(method)) {
                out.putBoolean("result", file.setLastModified(extras.getLong("time")));
            } else if (METHOD_CHMOD.equals(method)) {
                Os.chmod(file.getPath(), extras.getInt("permissions"));
                out.putBoolean("result", true);
            } else if (METHOD_LINK.equals(method)) {
                Os.symlink(extras.getString("path"), file.getPath());
                out.putBoolean("result", true);
            } else {
                out.putBoolean("result", false);
                out.putString("message", "Unsupported: " + method);
            }
        } catch (Exception error) {
            out.putBoolean("result", false);
            out.putString("message", error.toString());
        }
        return out;
    }

    private void emit(MatrixCursor rows, String documentId, File file) throws FileNotFoundException {
        if (file == null) {
            MatrixCursor.RowBuilder row = rows.newRow();
            row.add(Document.COLUMN_DOCUMENT_ID, owner);
            row.add(Document.COLUMN_DISPLAY_NAME, owner);
            row.add(Document.COLUMN_SIZE, 0L);
            row.add(Document.COLUMN_MIME_TYPE, Document.MIME_TYPE_DIR);
            row.add(Document.COLUMN_LAST_MODIFIED, 0L);
            row.add(Document.COLUMN_FLAGS, 0);
            return;
        }
        int flags = 0;
        if (file.isDirectory()) {
            if (file.canWrite()) {
                flags |= Document.FLAG_DIR_SUPPORTS_CREATE;
            }
        } else if (file.canWrite()) {
            flags |= Document.FLAG_SUPPORTS_WRITE;
        }
        File parent = file.getParentFile();
        if (parent != null && parent.canWrite()) {
            flags |= Document.FLAG_SUPPORTS_DELETE | Document.FLAG_SUPPORTS_RENAME;
        }
        String type = typeOf(file);
        String label = type != null ? type : file.getName();
        MatrixCursor.RowBuilder row = rows.newRow();
        row.add(Document.COLUMN_DOCUMENT_ID, documentId);
        row.add(Document.COLUMN_DISPLAY_NAME, label);
        row.add(Document.COLUMN_SIZE, file.length());
        row.add(Document.COLUMN_MIME_TYPE, mimeOf(file));
        row.add(Document.COLUMN_LAST_MODIFIED, file.lastModified());
        row.add(Document.COLUMN_FLAGS, flags);
        row.add(COLUMN_PATH, file.getAbsolutePath());
        if (type == null) {
            try {
                StructStat stat = Os.lstat(file.getPath());
                StringBuilder extra = new StringBuilder()
                        .append(stat.st_mode)
                        .append('|').append(stat.st_uid)
                        .append('|').append(stat.st_gid);
                if ((stat.st_mode & 0170000) == 0120000) {
                    extra.append('|').append(Os.readlink(file.getPath()));
                }
                row.add(COLUMN_EXTRAS, extra.toString());
            } catch (Exception ignored) {
            }
        }
    }
}
