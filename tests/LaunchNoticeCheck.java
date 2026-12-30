package cn.sky.bloom;

final class LaunchNoticeCheck {
  static void ok(boolean b,String message){if(!b)throw new AssertionError(message);}
  public static void main(String[] args)throws Exception{
    Release release=new Release("versionCode=35\nversionName=1.14.2\nnotes=示例");
    LaunchNotice disabled=new LaunchNotice();
    ok(!disabled.start(false)&&!disabled.start(true),"opt-out before network");
    LaunchNotice n=new LaunchNotice();
    ok(n.start(LaunchNotice.DEFAULT)&&!n.start(true),"once per launch, default on");
    ok(new LaunchNotice().start(true),"fresh launch, no six-hour throttle");
    for(int installed:new int[]{35,36}){
      n.offer(release,installed,"1.14.1",true);
      ok(n.show(true,true,1)==null,"not newer");
    }
    n.offer(null,34,"1.14.1",true);
    ok(n.show(true,true,1)==null,"offline");
    n.offer(release,34,"1.14.1",false);
    ok(n.show(true,true,2)==null,"disabled during request");
    n.offer(release,34,"1.14.1",true);
    ok(n.show(true,false,5)==null,"busy");
    ok(n.show(true,true,6000)==release,"defer until idle");
    ok(n.show(true,true,6500)==null,"no timer reset");
    ok(n.accept(true,11000)==null,"expired at 5 seconds without click");
    n.offer(release,34,"1.14.1",true);n.show(true,true,20);
    ok(n.accept(true,5019)==release&&n.accept(true,5019)==null,"single deliberate action");
    n.offer(release,34,"1.14.1",true);n.show(true,true,20);n.dismiss();
    ok(n.accept(true,21)==null&&n.show(true,true,22)==null,"pause or timeout");
    n.offer(release,34,"1.14.1",true);n.show(false,true,200);
    ok(n.show(true,true,201)==null,"disable clears pending");
    n.offer(release,34,"1.14.1",true);n.show(true,true,20);
    ok(n.accept(false,21)==null,"disabled before click");
    Release beta=new Release("versionCode=37\nversionName=1.14.4-beta.1\nnotes=示例");
    n.offer(beta,34,"1.14.1",true);ok(!n.discardOtherChannel(false)&&n.show(true,true,30)==null,"disable clears pending beta");
    n.offer(beta,34,"1.14.1",true);ok(n.show(true,true,40)==beta&&n.discardOtherChannel(false)
        &&n.accept(true,41)==null,"disable clears visible beta");
    n.offer(release,34,"1.14.1",true);ok(!n.discardOtherChannel(false)&&n.show(true,true,50)==release,"disabling beta retains stable");
    n.dismiss();
    Release paired=new Release("versionCode=35\nversionName=1.14.2-beta.1\nnotes=fixture\nsha256="+ "a".repeat(64)+"\nsignature=fixture");
    n.offer(paired,35,"1.14.2",true);
    ok(n.show(true,true,60)==paired,"same-code opposite channel visible");
    ok(n.discardOtherChannel(false)&&n.accept(true,61)==null,"switch off clears visible beta");
    Release pairedStable=new Release("versionCode=35\nversionName=1.14.2\nnotes=fixture\nsha256="+ "a".repeat(64)+"\nsignature=fixture");
    n.offer(pairedStable,35,"1.14.2-beta.1",true);
    ok(n.show(true,true,62)==pairedStable,"same-code stable visible");
    ok(n.discardOtherChannel(true)&&n.accept(true,63)==null,"switch on clears visible stable");
    n.offer(pairedStable,35,"1.14.2",true);
    ok(n.show(true,true,64)==null,"same installed release has no notice");
    // Retained state must switch observers without a fresh request or
    // delivering a late response back to the destroyed Activity.
    LaunchNotice retained=new LaunchNotice();
    ok(retained.start(true),"initial startup");
    int[] callbacks={0,0};
    Runnable old=()->callbacks[0]++,current=()->callbacks[1]++;
    retained.attach(old);retained.detach(old);
    retained.offer(release,34,"1.14.1",true);
    ok(callbacks[0]==1&&callbacks[1]==0,"late response must not notify old Activity");
    retained.attach(current);
    ok(!retained.start(true)&&callbacks[1]==1,"new Activity observes retained launch without restarting");
    ok(retained.show(true,true,100)==release,"in-flight result survives recreation");
    retained.dismiss();
    retained.detach(current);
    retained.attach(old);
    ok(retained.show(true,true,200)==null,"dismissed result does not repeat");
    retained.detach(old);
    System.out.println("PASS startup preference, new version, idle deferral, 5000 ms timeout, opt-in and retained observer");
  }
}
