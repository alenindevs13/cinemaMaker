package ru.cinemamaker.studio;

import java.util.Arrays;

/** Maps a rolling buffer of frame timestamps to seven evenly spaced echoes.
 * The slots move with the video clock even when preview frames are dropped. */
final class TrailHistory {
    static final int ECHOES=7, SLOTS=26;
    static final long STEP_US=100_000L;
    private static final long KEEP_US=29_000L;
    private final long[] at=new long[SLOTS];
    private int next;
    private long newest;
    TrailHistory(){clear();}
    void clear(){
        next=0;newest=-1;
        Arrays.fill(at,-1);
    }
    // Called before overwriting the full-resolution image of the preceding frame.
    int save(long timestamp){
        if(timestamp<0 || (newest>=0 && timestamp-newest<KEEP_US))return -1;
        int slot=next;
        next=(next+1)%SLOTS;
        at[slot]=newest=timestamp;
        return slot;
    }
    int find(long now,int echo){
        long goal=now-echo*STEP_US;
        long error=STEP_US/2;
        int selected=-1;
        for(int i=0;i<SLOTS;i++){
            if(at[i]<0)continue;
            long delta=Math.abs(at[i]-goal);
            if(delta<error){
                error=delta;
                selected=i;
            }
        }
        return selected;
    }
}
