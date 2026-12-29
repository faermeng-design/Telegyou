package org.telegram.messenger.voip;

/** Even, bounded dimensions for the actual Android capture region, including single-app sharing. */
public final class TelegyouCaptureSize {
    private TelegyouCaptureSize(){}
    public static int[] fit(int width,int height){
        if(width<=0||height<=0)return null;
        double scale=Math.min(1d,1280d/Math.max(width,height));
        int w=Math.max(16,(int)Math.ceil(width*scale/16d)*16);
        int h=Math.max(16,(int)Math.ceil(height*scale/16d)*16);
        return new int[]{w,h};
    }
}
