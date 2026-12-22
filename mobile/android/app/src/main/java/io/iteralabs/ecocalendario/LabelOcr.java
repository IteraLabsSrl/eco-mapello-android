package io.iteralabs.ecocalendario;

import android.graphics.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Small, offline, single-line OCR. Match individual connected components to glyphs
 * rendered with system typefaces, then accept only exact codes in the local glossary.
 * No autocorrection, confidence fallback, numeral-only codes or material decision.
 */
final class LabelOcr {
    static final int SIZE = 768;
    private static final int W=18, H=24;
    private record Glyph(char value, boolean[] mask, double aspect) {}
    private LabelOcr() {}

    static Rect region(int size) {
        return new Rect(size/16,size*3/8,size*15/16,size*5/8);
    }

    private static final class Templates {
        static final List<Glyph> GLYPHS = create();
        private static List<Glyph> create() {
            List<Glyph> all = new ArrayList<>();
            int size = 100;
            Bitmap bitmap = Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setTextSize(70);
            int[] rgb = new int[size*size];
            boolean[] ink = new boolean[rgb.length];
            for (String family : new String[]{"sans-serif","sans-serif-condensed","serif","monospace"}) {
                for (int style : new int[]{Typeface.NORMAL,Typeface.BOLD}) {
                    paint.setTypeface(Typeface.create(family,style));
                    // The packaging code prefixes contain no O. Only the digit 0 is valid.
                    for (char c : "ABCDEFGHIJKLMNPQRSTUVWXYZ0123456789/-".toCharArray()) {
                        canvas.drawColor(Color.WHITE);
                        canvas.drawText(String.valueOf(c),8,78,paint);
                        bitmap.getPixels(rgb,0,size,0,0,size,size);
                        for (int i=0;i<rgb.length;i++) ink[i]=(rgb[i]&255)<128;
                        Glyph glyph = glyph(c,ink,size,0,size);
                        if (glyph!=null) all.add(glyph);
                    }
                }
            }
            bitmap.recycle();
            return all;
        }
    }

    private static Glyph glyph(char value,boolean[] ink,int width,int start,int end) {
        int left=end, top=ink.length/width, right=-1, bottom=-1;
        for (int y=0;y<ink.length/width;y++) for (int x=start;x<end;x++) {
            if (!ink[y*width+x]) continue;
            left=Math.min(x,left); right=Math.max(x,right);
            top=Math.min(y,top); bottom=Math.max(y,bottom);
        }
        int w=right-left+1, h=bottom-top+1;
        if (w<2 || h<2) return null;
        boolean[] mask = new boolean[W*H];
        for (int y=0;y<H;y++) for (int x=0;x<W;x++) {
            int u=left+(2*x+1)*w/(2*W), v=top+(2*y+1)*h/(2*H);
            mask[y*W+x]=ink[v*width+u];
        }
        return new Glyph(value,mask,(double)w/h);
    }

    private static char identify(Glyph sample) {
        char result = 0;
        double best=0.17;
        for (var reference : Templates.GLYPHS) {
            double ratio = Math.abs(Math.log(reference.aspect/sample.aspect));
            if (ratio>0.5) continue;
            int diff=0;
            for (int k=0;k<sample.mask.length;k++) if (sample.mask[k]!=reference.mask[k]) diff++;
            double distance = (double)diff/sample.mask.length + 0.1*ratio;
            if (distance<best) {
                result=reference.value;
                best=distance;
            }
        }
        return result;
    }

    /** Otsu split on the central region. Reject low contrast, dense and cropped lines. */
    static String read(int[] rgb,List<Packaging.Rule> rules) {
        String token = line(rgb);
        return token == null ? null : Packaging.knownCode(rules,token);
    }

    private static String line(int[] rgb) {
        if (rgb.length != SIZE*SIZE) return null;
        Rect box=region(SIZE);
        int width=box.width(), height=box.height();
        int[] counts = new int[256], gray = new int[width*height];
        long sum = 0;
        for (int y=0;y<height;y++) for (int x=0;x<width;x++) {
            int pixel = rgb[(box.top+y)*SIZE+box.left+x];
            int value=(((pixel>>>16)&255)+2*((pixel>>>8)&255)+(pixel&255))/4;
            gray[y*width+x]=value;
            counts[value]++;
            sum+=value;
        }
        int threshold=-1, dark=0, below=0;
        long total=0;
        double best=0;
        for (int i=0;i<255;i++) {
            dark+=counts[i];
            total+=(long)i*counts[i];
            int light=gray.length-dark;
            if (dark<gray.length/100 || light<gray.length/100) continue;
            double gap=(double)(sum-total)/light - (double)total/dark;
            double score=(double)dark*light*gap*gap;
            if (gap>=55 && score>best) { best=score; threshold=i; below=dark; }
        }
        if (threshold<0) return null;
        boolean darkInk = below < gray.length/2;
        boolean[] ink=new boolean[gray.length];
        int totalInk=0;
        for (int i=0;i<ink.length;i++) {
            ink[i]=(gray[i]<=threshold)==darkInk;
            if (ink[i]) totalInk++;
        }
        Arrays.fill(gray,0);
        if (totalInk>ink.length/3) return null;
        // A and P may overlap horizontally due to kerning. Follow the strokes instead
        // of splitting only on blank columns. Process left to right, one glyph at a time.
        int[] queue=new int[ink.length];
        boolean[] part=new boolean[ink.length];
        int[] offsets={-1,1,-width,width};
        StringBuilder text=new StringBuilder();
        for (int x=0;x<width;x++) for (int y=0;y<height;y++) {
            int seed=y*width+x;
            if (!ink[seed]) continue;
            int length=1,end=x+1;
            queue[0]=seed;
            ink[seed]=false;
            boolean clipped=false;
            for (int i=0;i<length;i++) {
                int pos=queue[i];
                int column=pos%width;
                if (column==0 || column==width-1 || pos<width || pos>=ink.length-width) {
                    clipped=true;
                    continue;
                }
                end=Math.max(end,column+1);
                for (int step:offsets) {
                    int next=pos+step;
                    if (ink[next]) {
                        ink[next]=false;
                        queue[length++]=next;
                    }
                }
            }
            if (length<20) continue;
            if (clipped || text.length()>=9) return null;
            for (int i=0;i<length;i++) part[queue[i]]=true;
            Glyph token=glyph(' ',part,width,x,end);
            for (int i=0;i<length;i++) part[queue[i]]=false;
            if (token==null) return null;
            char letter=identify(token);
            if (letter==0) return null;
            text.append(letter);
        }
        return text.length()<3 ? null : text.toString();
    }
}
