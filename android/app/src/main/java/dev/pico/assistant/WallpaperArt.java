package dev.pico.assistant;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;
import android.util.LruCache;
import java.io.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Decode on a single worker. Never cache a personal image or persist the picker URI. */
final class WallpaperArt {
    static final String CUSTOM="custom";
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor();
    private static final LruCache<String,Bitmap> PRINTS=new LruCache<>(2);

    private static AtomicFile photo(Context context){
        return new AtomicFile(new File(context.getNoBackupFilesDir(),"pico-background.webp"));
    }

    static boolean hasPhoto(Context context){return photo(context).getBaseFile().isFile();}

    private static int resource(String id){
        // Preserve existing selections when upgrading the illustrated scenes.
        switch(id){
            case "afterglow": return R.drawable.pico_pixel;
            case "moonprint": return R.drawable.pico_dither;
            case "wildflowers": return R.drawable.pico_ascii;
            case "halftone": return R.drawable.pico_halftone;
            case "amber_tide": return R.drawable.pico_motion;
            case "stones": return R.drawable.pico_stones;
            case "loki": return R.drawable.pico_loki;
            case "eclipse": return R.drawable.pico_city;
            default: return 0;
        }
    }

    static void load(Context context,String id,boolean thumbnail,Consumer<Bitmap> ready){
        Context app=context.getApplicationContext();
        WORKER.execute(()->{
            Bitmap image=PRINTS.get(id);
            if(image==null){
                BitmapFactory.Options opts=new BitmapFactory.Options();
                if(thumbnail)opts.inSampleSize=4;
                if(CUSTOM.equals(id)){
                    try(InputStream in=photo(app).openRead()){
                        image=BitmapFactory.decodeStream(in,null,opts);
                    } catch(IOException ignored){}
                } else {
                    int res=resource(id);
                    image=res==0 ? Valley.landscape() : BitmapFactory.decodeResource(app.getResources(),res,opts);
                    if(!thumbnail && image!=null)PRINTS.put(id,image);
                }
            }
            if(thumbnail && image!=null && image.getWidth()>180)
                image=Bitmap.createScaledBitmap(image,180,180*image.getHeight()/image.getWidth(),true);
            Bitmap result=image;
            MAIN.post(()->ready.accept(result));
        });
    }

    static RectF cover(Bitmap image,int width,int height,RectF out){
        float scale=Math.max(width/(float)image.getWidth(),height/(float)image.getHeight());
        float x=(width-scale*image.getWidth())/2,y=(height-scale*image.getHeight())/2;
        out.set(x,y,width-x,height-y);
        return out;
    }

    static void prepare(Context context,Uri uri,Consumer<Bitmap> ready){
        Context app=context.getApplicationContext();
        WORKER.execute(()->{
            Bitmap image=null;
            try {
                Bitmap source=CloudImage.decodeLocal(app,uri,new String[1]);
                try {
                    Bitmap crop=Bitmap.createBitmap(720,1280,Bitmap.Config.ARGB_8888);
                    Canvas canvas=new Canvas(crop);
                    canvas.drawColor(Valley.NIGHT);
                    canvas.drawBitmap(source,null,cover(source,720,1280,new RectF()),new Paint(Paint.FILTER_BITMAP_FLAG));
                    image=crop;
                } finally { source.recycle(); }
            } catch(IOException | RuntimeException ignored){}
            Bitmap result=image;
            MAIN.post(()->ready.accept(result));
        });
    }

    static void store(Context context,Bitmap image,Consumer<Boolean> done){
        Context app=context.getApplicationContext();
        WORKER.execute(()->{
            AtomicFile file=photo(app);
            boolean saved=false;
            FileOutputStream out=null;
            try {
                if(image==null){
                    file.delete();
                    saved=!hasPhoto(app);
                } else {
                    ByteArrayOutputStream encoded=new ByteArrayOutputStream();
                    for(int quality:new int[]{82,65,45}){
                        encoded.reset();
                        if(!image.compress(Bitmap.CompressFormat.WEBP,quality,encoded))break;
                        if(encoded.size()>512*1024)continue;
                        out=file.startWrite();
                        encoded.writeTo(out);
                        file.finishWrite(out);
                        saved=true;
                        break;
                    }
                }
            } catch(IOException | RuntimeException error){
                if(out!=null)file.failWrite(out);
            }
            boolean success=saved;
            MAIN.post(()->done.accept(success));
        });
    }
}
