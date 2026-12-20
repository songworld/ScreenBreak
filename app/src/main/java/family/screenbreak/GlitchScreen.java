package family.screenbreak;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import java.util.Random;

/** A simulated CRT failure. Only local graphics, without rapid full-screen flashes. */
final class GlitchScreen {
    private static final int GREEN = 0xffa7ff54, CYAN = 0xff03dcca, PINK = 0xfff92d69;
    private static final int[] BARS = {0xffeeeecc, 0xffefda33, CYAN, 0xff28d96f, 0xffd139bc, PINK, 0xff416bea};
    private static final String[] MASK = {
        ".....#######.....",
        "...###########...",
        "..#############..",
        ".###############.",
        ".###############.",
        "#################",
        "###..#######..###",
        "##....#####....##",
        "##.....###.....##",
        "###...##.##...###",
        ".######...######.",
        "..#####...#####..",
        "....#########....",
        "....#.#.#.#.#....",
        "....#.#.#.#.#...."
    };
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random random = new Random();
    private final Shader glow = new RadialGradient(480, 202, 362, 0xff103220, 0xff03080b, Shader.TileMode.CLAMP);
    private final Typeface mono = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);

    void draw(Canvas c, String footer) {
        int phase = (int)((SystemClock.uptimeMillis()/1000) % 12);
        p.setShader(glow);
        c.drawRect(0,0,960,540,p);
        p.setShader(null);
        interference(c, phase);
        write(c, "SYS.  0xE017    //    VIDEO CORE", 47, 51, 13, 0xff81a295, Paint.Align.LEFT);
        write(c, "SIGNAL LOST  ■", 913, 51, 13, PINK, Paint.Align.RIGHT);
        rect(c,47,64,866,1,0xff314540);
        skull(c, 4, PINK, phase);
        skull(c, -4, CYAN, phase);
        skull(c, 0, GREEN, phase);
        write(c, "SYSTEM HACKED", 483, 282, 48, PINK, Paint.Align.CENTER);
        write(c, "SYSTEM HACKED", 477, 282, 48, CYAN, Paint.Align.CENTER);
        write(c, "SYSTEM HACKED", 480, 282, 48, 0xffeeffe5, Paint.Align.CENTER);
        rect(c, 295, 264, 136, 2, 0xcc071017);
        rect(c, 552, 249, 153, 2, 0xbb091a12);
        write(c, "系统异常   /   视频信号已中断", 480, 327, 21, GREEN, Paint.Align.CENTER);
        rect(c, 344, 360, 272, 6, 0xff273831);
        for (int i=0; i<34; i++) {
            if (i<9 || i==12 || i==19 || i==30) rect(c,344+i*8,360,6,6,i<9 ? GREEN : 0xff739888);
        }
        write(c, "RECOVERY FAILED   [ 0x0000FA17 ]", 480, 390, 12, 0xff94b3a2, Paint.Align.CENTER);
        rect(c,47,464,866,1,0xff314540);
        write(c, footer, 480, 497, 15, 0xffc4d6cc, Paint.Align.CENTER);
        write(c, "CH  00  /  OFFLINE", 47, 497, 12, 0xff81a295, Paint.Align.LEFT);
        write(c, "SYNC  ──  FAIL", 913, 497, 12, PINK, Paint.Align.RIGHT);
        for (int y=0; y<540; y+=3) rect(c,0,y,960,.65f,0x44000000);
    }

    private void skull(Canvas c, int dx, int color, int phase) {
        for (int row=0; row<MASK.length; row++) {
            String bits = MASK[row];
            int x = 412 + dx + (row==5 ? 5 : row==10 ? -4 : 0);
            if (phase%4 == 1 && row==8) x -= 7;
            for (int i=0;i<bits.length();i++) {
                if (bits.charAt(i)=='#') rect(c,x+8*i,91+row*8,8,8,color);
            }
        }
    }

    private void interference(Canvas c, int phase) {
        random.setSeed(451);
        for (int i=0;i<400;i++) {
            int x=random.nextInt(205);
            if ((i&1)==1) x=959-x;
            rect(c,x,random.nextInt(540),1+random.nextInt(3),20+random.nextInt(280),0x0a9ff1e2);
        }
        for(int i=0;i<2;i++) {
            c.save();
            if(i==1) { c.translate(960,540); c.rotate(180); }
            for (int j=0;j<7;j++) {
                int h=17+random.nextInt(34);
                rect(c, j*23, 142-h, 23, h, (BARS[j]&0xffffff)|0xbb000000);
                rect(c, j*23-11, 146, 23, 5, BARS[(j+3)%7]);
            }
            for(int j=0;j<62;j++) {
                int y=85+random.nextInt(340);
                int w=random.nextInt(190);
                int color=BARS[random.nextInt(7)]&0xffffff;
                rect(c,0,y,w,1+random.nextInt(5),0x41000000|color);
                rect(c,w,y,random.nextInt(44),1,0xa0000000|color);
            }
            c.restore();
        }
        random.setSeed(100+phase);
        for(int i=0;i<110;i++) {
            int x=random.nextInt(217);
            if ((i&1)==1) x=960-x;
            rect(c,x,random.nextInt(540),random.nextInt(38),1,0x997ae6bc);
        }
        rect(c,0,186+phase*2,322,1,0x6044ecca);
        rect(c,685,308-phase,275,2,0x88ec2044);
    }

    private void write(Canvas c,String s,float x,float y,float size,int color,Paint.Align align) {
        p.setColor(color);
        p.setTextSize(size);
        p.setTextAlign(align);
        p.setTypeface(mono);
        c.drawText(s,x,y,p);
    }

    private void rect(Canvas c,float x,float y,float width,float height,int color) {
        p.setColor(color);
        c.drawRect(x,y,x+width,y+height,p);
    }
}
