package com.zane.cb360;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import java.io.IOException;
import java.io.OutputStream;

/** Writes an owned snapshot without opening another Activity or interrupting USB capture. */
public final class SnapshotExporter {
    public interface Callback { void complete(String message); }
    private SnapshotExporter() {}
    public static void save(Context context,Bitmap owned,Callback callback) {
        if(Build.VERSION.SDK_INT<29) throw new IllegalArgumentException("旧版 Android 请使用文件保存界面");
        ContentResolver resolver=context.getApplicationContext().getContentResolver();
        new Thread(()->{
            Uri uri=null; String message;
            try {
                ContentValues values=new ContentValues();
                values.put(MediaStore.Images.Media.DISPLAY_NAME,"CB360-"+System.currentTimeMillis()+".png");
                values.put(MediaStore.Images.Media.MIME_TYPE,"image/png");
                values.put(MediaStore.Images.Media.RELATIVE_PATH,Environment.DIRECTORY_PICTURES+"/CB360");
                values.put(MediaStore.Images.Media.IS_PENDING,1);
                uri=resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),values);
                if(uri==null) throw new IOException("无法创建照片");
                try(OutputStream output=resolver.openOutputStream(uri)) {
                    if(output==null || !owned.compress(Bitmap.CompressFormat.PNG,100,output)) throw new IOException("无法写入照片");
                }
                values.clear(); values.put(MediaStore.Images.Media.IS_PENDING,0);
                if(resolver.update(uri,values,null,null)!=1) throw new IOException("照片发布失败");
                message="照片已保存到相册 Pictures/CB360";
            } catch(IOException | RuntimeException e) {
                if(uri!=null) try { resolver.delete(uri,null,null); } catch(RuntimeException ignored) { }
                message="保存失败："+e.getMessage();
            } finally { owned.recycle(); }
            String result=message;
            new Handler(Looper.getMainLooper()).post(()->callback.complete(result));
        },"cb360-photo").start();
    }
}
