package ru.cinemamaker.studio;

public final class TrailHistoryTest {
    public static void main(String[] args) {
        TrailHistory history=new TrailHistory();
        long[] times=new long[TrailHistory.SLOTS];
        int checks=0;
        for(int fps : new int[]{24,25,30,50,60,90,120}) {
            history.clear();
            for(int frame=0;frame<fps*6;frame++){
                long now=Math.round(1000000.0*frame/fps);
                for(int j=1;j<=7;j++){
                    int slot=history.find(now,j);
                    if(now<j*100000L-50000){
                        if(slot!=-1)throw new AssertionError("Premature echo");
                    }else if(now>=j*100000L){
                        if(slot<0)throw new AssertionError("Missing echo");
                        long delta=Math.abs(now-times[slot]-100000L*j);
                        if(delta>22000L || (fps==30&&delta>1))throw new AssertionError(fps+" fps error "+delta);
                        checks++;
                    }
                }
                int slot=history.save(now);
                if(slot>=0)times[slot]=now;
            }
        }
        history.clear();
        if(history.find(800000,1)!=-1)throw new AssertionError("Seek left stale images");
        System.out.println("Passed "+checks+" timestamp checks at 24–120 fps");
    }
}
