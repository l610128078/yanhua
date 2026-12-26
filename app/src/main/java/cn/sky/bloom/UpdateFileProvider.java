package cn.sky.bloom;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

/** Read-only one-file grant for the system installer; no external write or directory listing. */
public final class UpdateFileProvider extends ContentProvider {
  static final String AUTHORITY = "cn.sky.bloom.update";
  static final String MIME = "application/vnd.android.package-archive";

  static File directory(Context c) { return new File(c.getCacheDir(), "verified-updates"); }
  static Uri uri(File file) { return new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(file.getName()).build(); }

  private File resolve(Uri uri) throws FileNotFoundException {
    if (!AUTHORITY.equals(uri.getAuthority()) || uri.getPathSegments().size() != 1)
      throw new FileNotFoundException();
    String name = uri.getLastPathSegment();
    if (name == null || !name.matches("SkyBloom-[0-9]{1,6}(\\.[0-9]{1,6}){1,2}\\.apk"))
      throw new FileNotFoundException();
    File file = new File(directory(getContext()), name);
    if (!file.isFile()) throw new FileNotFoundException();
    return file;
  }

  @Override public boolean onCreate() { return true; }
  @Override public String getType(Uri uri) { return MIME; }
  @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
    if (!"r".equals(mode)) throw new FileNotFoundException();
    return ParcelFileDescriptor.open(resolve(uri), ParcelFileDescriptor.MODE_READ_ONLY);
  }
  @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
    try {
      File file = resolve(uri);
      String[] columns = projection == null ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : projection;
      MatrixCursor out = new MatrixCursor(columns, 1);
      Object[] row = new Object[columns.length];
      for (int i = 0; i < columns.length; i++) {
        if (OpenableColumns.DISPLAY_NAME.equals(columns[i])) row[i] = file.getName();
        else if (OpenableColumns.SIZE.equals(columns[i])) row[i] = file.length();
      }
      out.addRow(row);
      return out;
    } catch (FileNotFoundException missing) { return null; }
  }
  @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
  @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
  @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException(); }
}
