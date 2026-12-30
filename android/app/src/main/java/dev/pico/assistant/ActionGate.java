package dev.pico.assistant;

import android.app.AlertDialog;
import android.os.SystemClock;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/** Worker requests a main-thread decision; cancellation revokes every outstanding callback. */
final class ActionGate {
    private final MainActivity activity;
    private final BooleanSupplier current;
    private AlertDialog dialog;
    private volatile Pending waiting;
    private static final class Pending {
        final AtomicBoolean decided=new AtomicBoolean();
        final CountDownLatch signal=new CountDownLatch(1);
        volatile DeviceStep.Outcome[] results;
        void decline() {
            if(decided.compareAndSet(false,true)) signal.countDown();
        }
    }
    ActionGate(MainActivity activity,BooleanSupplier current) {
        this.activity=activity;this.current=current;
    }

    DeviceStep.Outcome[] perform(ToolCall[] steps,int offset) throws InterruptedException {
        Pending ticket=new Pending();
        waiting=ticket;
        activity.runOnUiThread(()->request(ticket,steps,offset));
        try {
            if(!ticket.signal.await(90,TimeUnit.SECONDS)) {
                ticket.decline();
                activity.runOnUiThread(()->{if(dialog!=null)dialog.dismiss();});
                ticket.signal.await(2,TimeUnit.SECONDS);
            }
            return ticket.results;
        } finally { ticket.decline();waiting=null; }
    }
    void cancel() {
        PhoneOperator.close(this);
        Pending ticket=waiting;
        if(ticket!=null) ticket.decline();
        if(dialog!=null) dialog.dismiss();
    }
    private boolean allowed() {
        return current.getAsBoolean() && activity.canExecuteOnline(PhoneOperator.owns(this));
    }
    private void request(Pending ticket,ToolCall[] steps,int offset) {
        if(!allowed() || ticket.decided.get()) { ticket.decline();return; }
        if(steps.length==1 && (OperatorScreen.tool(steps[0].name) || "play_music".equals(steps[0].name))){
            boolean review=DeviceStep.needsReview(activity,steps,false);
            if(review)activity.workStage("Waiting for your review");
            PhoneOperator.dispatch(this,steps[0],review,
                    ()->!ticket.decided.get() && allowed() && OperatorApps.permitted(activity,steps[0]),
                    ()->{ticket.decline();activity.stopOperator(this);},outcome->{
                        if(!ticket.decided.compareAndSet(false,true))return;
                        try{
                            ticket.results=new DeviceStep.Outcome[]{outcome};
                            activity.observed(steps[0],outcome,offset+1);
                        }finally{ticket.signal.countDown();}
                    });
            return;
        }
        Runnable run=()->{
            if(!ticket.decided.compareAndSet(false,true))return;
            try {
                if(!allowed()) return;
                DeviceStep.Outcome[] outcomes=new DeviceStep.Outcome[steps.length];
                ticket.results=outcomes;
                for(int i=0;i<steps.length;i++) {
                    if(!allowed()) break;
                    outcomes[i]=DeviceStep.run(activity,steps[i]);
                    activity.observed(steps[i],outcomes[i],offset+i+1);
                    if(!outcomes[i].ok) break;
                }
            } finally { ticket.signal.countDown(); }
        };
        if(!DeviceStep.needsReview(activity,steps,false)) { run.run();return; }
        activity.workStage("Waiting for your review");
        activity.pauseTurnVoice();
        dialog=new AlertDialog.Builder(activity).setTitle("Review phone actions")
                .setMessage(DeviceStep.preview(steps)+"Pico will share the status of these steps with your chat model.")
                .setPositiveButton("Continue",(d,w)->run.run())
                .setNegativeButton("Stop",(d,w)->ticket.decline())
                .setOnCancelListener(d->ticket.decline()).show();
        dialog.setOnDismissListener(d->{ ticket.decline();dialog=null; });
    }
}
