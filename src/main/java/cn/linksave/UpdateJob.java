package cn.linksave;

import android.app.job.*;
import java.util.concurrent.Future;

public final class UpdateJob extends JobService {
    private Future<?> task;
    private JobParameters active;
    @Override public boolean onStartJob(JobParameters p){
        if(!Updates.enabled(this))return false;
        active=p;
        task=Updates.check(this,false,ok->{
            if(active==p){active=null;jobFinished(p,false);}
        });
        return true;
    }
    @Override public boolean onStopJob(JobParameters p){
        active=null;
        if(task!=null)task.cancel(true);
        return false;
    }
}
