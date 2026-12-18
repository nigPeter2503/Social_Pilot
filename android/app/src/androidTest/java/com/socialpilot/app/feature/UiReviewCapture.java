package com.socialpilot.app.feature;
public final class UiReviewCapture {
 private UiReviewCapture(){}
 public static void save(android.app.Activity activity,android.view.View view,String name){int w=view.getWidth(),h=view.getHeight();if(w<=0||h<=0)throw new AssertionError("Unlaid out UI");var bitmap=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888);view.draw(new android.graphics.Canvas(bitmap));try(var out=activity.openFileOutput(name,0)){bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}catch(java.io.IOException e){throw new AssertionError(e);}finally{bitmap.recycle();}}
}
