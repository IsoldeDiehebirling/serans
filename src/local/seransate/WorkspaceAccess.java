package local.seransate;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/** A single user-selected directory, accessed only through its persisted Android grant. */
final class WorkspaceAccess {
    private static final int READ = Intent.FLAG_GRANT_READ_URI_PERMISSION;
    private static final int WRITE = Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private static final int MAX_ENTRIES = 128;
    private static final int MAX_BYTES = 64 * 1024;
    private static final String DIRECTORY = "directory";
    private static final String LABEL = "label";
    private static final String WRITABLE = "writable";
    private static final String[] ROOT_COLUMNS = {Document.COLUMN_DISPLAY_NAME, Document.COLUMN_FLAGS};
    private static final String[] FILE_COLUMNS = {
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE, Document.COLUMN_FLAGS
    };

    private final ContentResolver resolver;
    private final SharedPreferences settings;

    WorkspaceAccess(Context context) {
        resolver = context.getContentResolver();
        settings = context.getSharedPreferences("serans-workspace", Context.MODE_PRIVATE);
    }

    Intent pickDirectory(boolean writable) {
        return new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(
                READ | (writable ? WRITE : 0) | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                        | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
    }

    synchronized JSONObject acceptDirectory(Intent data, boolean writableRequested)
            throws IOException, JSONException {
        Uri tree = data == null ? null : data.getData();
        if (tree == null || !"content".equals(tree.getScheme()) || !DocumentsContract.isTreeUri(tree)
                || (data.getFlags() & READ) == 0) {
            throw new IOException("Android 没有返回可读取的工作区授权。");
        }

        Uri previous = savedTree();
        int oldFlags = persistedFlags(tree);
        int newFlags = data.getFlags() & (writableRequested ? READ | WRITE : READ);
        int addedFlags = newFlags & ~oldFlags;
        try {
            resolver.takePersistableUriPermission(tree, newFlags);
            String label;
            boolean writable;
            try (Cursor cursor = resolver.query(rootDocument(tree), ROOT_COLUMNS, null, null, null)) {
                if (cursor == null || !cursor.moveToFirst()) {
                    throw new IOException("无法打开所选目录。");
                }
                label = cursor.getString(0);
                writable = (newFlags & WRITE) != 0
                        && (cursor.getInt(1) & Document.FLAG_DIR_SUPPORTS_CREATE) != 0;
            }
            if (!settings.edit().putString(DIRECTORY, tree.toString())
                    .putString(LABEL, label == null || label.isEmpty() ? "工作区" : label)
                    .putBoolean(WRITABLE, writable).commit()) {
                throw new IOException("无法保存工作区授权。");
            }
        } catch (RuntimeException | IOException failure) {
            release(tree, addedFlags);
            if (failure instanceof IOException) throw (IOException) failure;
            throw new IOException("无法保留所选目录的授权。", failure);
        }

        if (previous != null && !previous.equals(tree)) release(previous, persistedFlags(previous));
        if (!settings.getBoolean(WRITABLE, false)) release(tree, persistedFlags(tree) & WRITE);
        return state();
    }

    synchronized JSONObject state() throws JSONException {
        int flags = persistedFlags(savedTree());
        boolean selected = (flags & READ) != 0;
        return new JSONObject().put("selected", selected)
                .put("writable", selected && settings.getBoolean(WRITABLE, false) && (flags & WRITE) != 0)
                .put("label", selected ? settings.getString(LABEL, "工作区") : "");
    }

    synchronized void revoke() throws IOException {
        Uri previous = savedTree();
        release(previous, persistedFlags(previous));
        if (!settings.edit().clear().commit()) throw new IOException("已撤销系统授权，但无法清除目录设置。");
    }

    synchronized JSONObject list() throws IOException, JSONException {
        Uri tree = requireTree(false);
        JSONArray entries = new JSONArray();
        try (Cursor cursor = listChildren(tree)) {
            int count = 0;
            while (cursor.moveToNext()) {
                if (count++ == MAX_ENTRIES) {
                    return new JSONObject().put("entries", entries).put("truncated", true);
                }
                if (!readable(cursor)) continue;
                entries.put(new JSONObject().put("id", entryId(tree, cursor.getString(0)))
                        .put("name", cursor.getString(1)).put("mime", cursor.getString(2))
                        .put("size", cursor.isNull(3) ? JSONObject.NULL : cursor.getLong(3))
                        .put("writable", false));
            }
        } catch (RuntimeException failure) {
            throw new IOException("无法列出工作区文本文件。", failure);
        }
        return new JSONObject().put("entries", entries).put("truncated", false);
    }

    synchronized String readText(String id) throws IOException {
        Uri tree = requireTree(false);
        try (Cursor cursor = listChildren(tree)) {
            int count = 0;
            while (count++ < MAX_ENTRIES && cursor.moveToNext()) {
                String document = cursor.getString(0);
                if (readable(cursor) && entryId(tree, document).equals(id)) {
                    return readUtf8(DocumentsContract.buildDocumentUriUsingTree(tree, document));
                }
            }
        } catch (RuntimeException failure) {
            throw new IOException("无法读取所选文件。", failure);
        }
        throw new IOException("该文件已变动，请刷新工作区后重新选择。");
    }

    synchronized JSONObject saveNewText(String name, String text) throws IOException, JSONException {
        Uri tree = requireTree(true);
        String fileName = validName(name);
        if (text == null || text.length() > MAX_BYTES || text.indexOf('\0') >= 0) {
            throw new IOException("只可保存不超过 64 KB 的文本。");
        }
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_BYTES) throw new IOException("只可保存不超过 64 KB 的文本。");

        Uri created = null;
        try {
            Uri result = DocumentsContract.createDocument(resolver, rootDocument(tree), "text/plain", fileName);
            if (result == null || !tree.getAuthority().equals(result.getAuthority())) {
                throw new IOException("文件提供方无法创建新文件。");
            }
            String newId = DocumentsContract.getDocumentId(result);
            if (DocumentsContract.getTreeDocumentId(tree).equals(newId)) {
                throw new IOException("文件提供方没有返回有效的新文件。");
            }
            created = DocumentsContract.buildDocumentUriUsingTree(tree, newId);
            try (OutputStream stream = resolver.openOutputStream(created, "wt")) {
                if (stream == null) throw new IOException("文件提供方无法写入新文件。");
                stream.write(bytes);
            }
        } catch (RuntimeException | IOException failure) {
            if (created != null) {
                try {
                    DocumentsContract.deleteDocument(resolver, created);
                } catch (IOException | RuntimeException ignored) {
                    // A provider can refuse deletion. Existing workspace files remain untouched.
                }
            }
            if (failure instanceof IOException) throw (IOException) failure;
            throw new IOException("无法保存新的工作区文件。", failure);
        }

        String savedName = fileName;
        try (Cursor cursor = resolver.query(created, ROOT_COLUMNS, null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) savedName = cursor.getString(0);
        } catch (RuntimeException ignored) {
            // The content was written before this optional display-name query.
        }
        return new JSONObject().put("name", savedName);
    }

    private Uri savedTree() {
        String saved = settings.getString(DIRECTORY, "");
        return saved.isEmpty() ? null : Uri.parse(saved);
    }

    private int persistedFlags(Uri tree) {
        if (tree == null) return 0;
        for (UriPermission permission : resolver.getPersistedUriPermissions()) {
            if (tree.equals(permission.getUri())) {
                return (permission.isReadPermission() ? READ : 0) | (permission.isWritePermission() ? WRITE : 0);
            }
        }
        return 0;
    }

    private void release(Uri tree, int flags) {
        if (tree == null || flags == 0) return;
        try {
            resolver.releasePersistableUriPermission(tree, flags);
        } catch (SecurityException ignored) {
            // Android may already have removed the grant while a provider was unavailable.
        }
    }

    private Uri requireTree(boolean write) throws IOException {
        Uri tree = savedTree();
        int flags = persistedFlags(tree);
        if ((flags & READ) == 0) throw new IOException("请先在系统文件选择器授权工作区。");
        if (write && ((flags & WRITE) == 0 || !settings.getBoolean(WRITABLE, false))) {
            throw new IOException("当前工作区只有查看权限。");
        }
        return tree;
    }

    private Cursor listChildren(Uri tree) throws IOException {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
        Cursor cursor = resolver.query(children, FILE_COLUMNS, null, null, null);
        if (cursor == null) throw new IOException("文件提供方没有返回目录内容。");
        return cursor;
    }

    private static Uri rootDocument(Uri tree) {
        return DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
    }

    private static boolean readable(Cursor row) {
        String mime = row.getString(2);
        return !row.isNull(0) && !row.isNull(1) && mime != null
                && (mime.startsWith("text/") || mime.equals("application/json") || mime.equals("application/xml"))
                && (row.getInt(4) & Document.FLAG_VIRTUAL_DOCUMENT) == 0
                && (row.isNull(3) || row.getLong(3) <= MAX_BYTES);
    }

    private static String entryId(Uri tree, String document) {
        try {
            byte[] bytes = (tree.toString() + '\n' + document).getBytes(StandardCharsets.UTF_8);
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            return Base64.encodeToString(digest, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("SHA-256 unavailable", failure);
        }
    }

    private String readUtf8(Uri document) throws IOException {
        try (InputStream stream = resolver.openInputStream(document)) {
            if (stream == null) throw new IOException("文件提供方没有返回文件内容。");
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = stream.read(buffer)) != -1) {
                if (bytes.size() + count > MAX_BYTES) throw new IOException("所选文件超过 64 KB。");
                bytes.write(buffer, 0, count);
            }
            String text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes.toByteArray())).toString();
            if (text.indexOf('\0') >= 0) throw new IOException("所选文件不是可读文本。");
            return text.startsWith("\ufeff") ? text.substring(1) : text;
        } catch (java.nio.charset.CharacterCodingException failure) {
            throw new IOException("请选择 UTF-8 编码的文本文件。", failure);
        }
    }

    private static String validName(String input) throws IOException {
        String name = input == null ? "" : input.trim();
        if (name.isEmpty() || name.length() > 96 || name.startsWith(".") || name.contains("/")
                || name.contains("\\") || name.codePoints().anyMatch(Character::isISOControl)) {
            throw new IOException("请输入有效的文本文件名。");
        }
        return name.toLowerCase(Locale.ROOT).endsWith(".txt") ? name : name + ".txt";
    }
}
