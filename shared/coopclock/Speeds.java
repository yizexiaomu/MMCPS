package coopclock;

/** Canonical decimal rates shared by both sides. Wire values never depend on slider indices. */
public final class Speeds{
    public static final String channel="coop-clock-160";
    public static final String[] rates={"0.0625","0.125","0.25","0.5","0.75","1","1.25","1.5","1.75","2","2.5","3","3.5","4","5","6","7","8","10","12","16"};
    public static final int normal=5;
    public static int index(String rate){
        if("1/16".equals(rate)) return 0;
        if("1/8".equals(rate)) return 1;
        if("1/4".equals(rate)) return 2;
        if("1/2".equals(rate)) return 3;
        for(int i=0;i<rates.length;i++) if(rates[i].equals(rate)) return i;
        return -1;
    }
    private Speeds(){}
}
