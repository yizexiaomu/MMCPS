package cooptech;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.*;
import arc.scene.Element;
import arc.scene.ui.layout.*;
import arc.util.*;
import mindustry.ui.dialogs.BaseDialog;
import static mindustry.Vars.*;
import static coopclock.Words.ui;

/** Snapshot only. No renderer accesses live server objects or executes server-provided commands. */
final class HistoryChart{
    static void install(){netClient.addPacketHandler("mmcps-graph",HistoryChart::show);}
    static void show(String data){
        if(data==null||data.length()>6000||!net.client()||!state.isGame())return;
        String[] rows=data.split(";");
        if(rows.length<2||rows.length>121||!rows[0].matches("[\\p{L}\\p{N}_+(). -]{1,100}"))return;
        float[][] values=new float[3][rows.length-1];
        try{
            for(int i=1;i<rows.length;i++){
                String[] v=rows[i].split(",");if(v.length!=3)return;
                for(int j=0;j<3;j++){
                    float x=Float.parseFloat(v[j]);
                    if(x<0||x>1e9f||!Float.isFinite(x))return;
                    values[j][i-1]=x;
                }
            }
        }catch(NumberFormatException e){return;}
        BaseDialog d=new BaseDialog(ui("区块性能")+" · "+rows[0]);
        d.name="mmcps-graph";
        String[] labels={"TPS",ui("平均帧耗时")+" · ms",ui("全服已用堆")+" · MiB"};
        Color[] colors={Color.valueOf("5edcc1"),Color.valueOf("ffbb62"),Color.valueOf("80bbff")};
        Table body=new Table();
        float w=Math.min(560,Core.graphics.getWidth()/Scl.scl()*.76f);
        body.add("[lightgray]"+ui("最近采样")+" · "+(rows.length-1)+" s").left().row();
        for(int i=0;i<3;i++){
            float[] series=values[i];
            float peak=0;for(float x:series)peak=Math.max(peak,x);
            body.add(labels[i]+"     "+Strings.fixed(series[series.length-1],2)+"    [lightgray]Max "+Strings.fixed(peak,2)).color(colors[i]).left().padTop(9).row();
            body.add(new Plot(series,Math.max(.01f,peak),colors[i])).size(w,72).padTop(5).row();
        }
        d.cont.pane(body).grow().pad(6);d.addCloseButton();d.show();
    }
    static final class Plot extends Element{
        final float[] series;final float peak;final Color color;
        Plot(float[] series,float peak,Color tint){this.series=series;this.peak=peak;this.color=tint;}
        @Override public void draw(){
            Draw.color(Color.valueOf("1d242d"));Fill.crect(x,y,width,height);
            Draw.color(Color.valueOf("364350"));Lines.stroke(1);
            for(int i=0;i<=4;i++)Lines.line(x,y+i*height/4,x+width,y+i*height/4);
            Draw.color(color);Lines.stroke(2);
            float dx=width/Math.max(1,series.length-1),last=y+4+(height-8)*series[0]/peak;
            for(int i=1;i<series.length;i++){
                float cy=y+4+(height-8)*series[i]/peak;Lines.line(x+(i-1)*dx,last,x+i*dx,cy);last=cy;
            }
            Fill.circle(x+(series.length-1)*dx,last,3);Lines.stroke(1);Draw.reset();
        }
    }
}
