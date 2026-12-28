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
      n.offer(release,installed,true);
      ok(n.show(true,true,1)==null,"not newer");
    }
    n.offer(null,34,true);
    ok(n.show(true,true,1)==null,"offline");
    n.offer(release,34,false);
    ok(n.show(true,true,2)==null,"disabled during request");
    n.offer(release,34,true);
    ok(n.show(true,false,5)==null,"busy");
    ok(n.show(true,true,6000)==release,"defer until idle");
    ok(n.show(true,true,6500)==null,"no timer reset");
    ok(n.accept(true,11000)==null,"expired at 5 seconds without click");
    n.offer(release,34,true);n.show(true,true,20);
    ok(n.accept(true,5019)==release&&n.accept(true,5019)==null,"single deliberate action");
    n.offer(release,34,true);n.show(true,true,20);n.dismiss();
    ok(n.accept(true,21)==null&&n.show(true,true,22)==null,"pause or timeout");
    n.offer(release,34,true);n.show(false,true,200);
    ok(n.show(true,true,201)==null,"disable clears pending");
    n.offer(release,34,true);n.show(true,true,20);
    ok(n.accept(false,21)==null,"disabled before click");
    System.out.println("PASS startup preference, new version, idle deferral, 5000 ms timeout and opt-in");
  }
}
