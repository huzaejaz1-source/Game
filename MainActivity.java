package com.turborace;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import android.content.Context;
import android.net.wifi.WifiManager;
import android.text.format.Formatter;
import java.io.*;
import java.net.*;
import java.util.Random;

public class MainActivity extends Activity {
    static final int PORT=45821;
    TextView status;
    ServerSocket server;
    Socket controller;
    PrintWriter toTv;
    volatile String control="GO";
    volatile boolean paired=false;
    int lane=0, speed=1, selectedCar=0, selectedTrack=0;
    GameView game;
    String[] cars={"GT SPORT","RALLY X","SUPERCAR","TRACK PRO"};
    String[] tracks={"CITY CIRCUIT","DESERT RUN","NIGHT ROAD","COASTAL GP"};

    int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}
    TextView label(String s,int size){
        TextView t=new TextView(this); t.setText(s); t.setTextColor(Color.WHITE);
        t.setTextSize(size); t.setGravity(Gravity.CENTER); return t;
    }
    Button btn(String s){ Button b=new Button(this); b.setText(s); b.setTextSize(16); return b; }
    LinearLayout base(){
        LinearLayout l=new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER); l.setPadding(dp(18),dp(12),dp(18),dp(12));
        l.setBackgroundColor(Color.rgb(12,18,31)); return l;
    }
    void add(LinearLayout l, View v, int h){
        l.addView(v,new LinearLayout.LayoutParams(-1,h<0?h:dp(h)));
    }
    @Override public void onCreate(Bundle b){super.onCreate(b); getWindow().getDecorView().setSystemUiVisibility(5894|1024|512); showChoice();}
    void showChoice(){
        LinearLayout l=base(); add(l,label("TURBO RACE",34),65);
        add(l,label("CHOOSE YOUR DEVICE",17),42);
        Button tv=btn("📺  TV MODE"); add(l,tv,58); tv.setOnClickListener(v->showTvSetup());
        Button ph=btn("📱  PHONE CONTROLLER"); add(l,ph,58); ph.setOnClickListener(v->showPhoneSetup());
        add(l,label("Both devices must use the same Wi-Fi network.",13),45);
        setContentView(l);
    }
    String localIp(){
        try {
            WifiManager wm=(WifiManager)getApplicationContext().getSystemService(WIFI_SERVICE);
            int ip=wm.getConnectionInfo().getIpAddress();
            return Formatter.formatIpAddress(ip);
        } catch(Exception e){return "Find IP in Wi-Fi settings";}
    }
    void showTvSetup(){
        LinearLayout l=base(); add(l,label("TV RACE DISPLAY",28),55);
        add(l,label("Choose car and track",16),35);
        Button car=btn("CAR: "+cars[selectedCar]+"  ◀ / ▶"); add(l,car,50);
        car.setOnClickListener(v->{selectedCar=(selectedCar+1)%cars.length;car.setText("CAR: "+cars[selectedCar]+"  ◀ / ▶");});
        Button track=btn("TRACK: "+tracks[selectedTrack]+"  ◀ / ▶"); add(l,track,50);
        track.setOnClickListener(v->{selectedTrack=(selectedTrack+1)%tracks.length;track.setText("TRACK: "+tracks[selectedTrack]+"  ◀ / ▶");});
        status=label("Starting local connection…",18); add(l,status,70);
        Button start=btn("START RACE"); add(l,start,55);
        start.setOnClickListener(v->startGameOnTv());
        Button back=btn("BACK"); add(l,back,45); back.setOnClickListener(v->showChoice());
        setContentView(l);
        new Thread(()->{
            try{
                server=new ServerSocket(PORT);
                String code=String.format("%06d",new Random().nextInt(1000000));
                String ip=localIp();
                runOnUiThread(()->status.setText("PAIRING CODE\n"+code+"\nTV IP: "+ip+"\nOpen Phone Mode and enter both."));
                while(!isFinishing()){
                    Socket s=server.accept();
                    BufferedReader in=new BufferedReader(new InputStreamReader(s.getInputStream()));
                    PrintWriter out=new PrintWriter(s.getOutputStream(),true);
                    String got=in.readLine();
                    if(code.equals(got)){
                        controller=s; out.println("CONNECTED"); paired=true;
                        runOnUiThread(()->status.setText("PHONE CONNECTED ✓\nPress START RACE"));
                        new Thread(()->readControls(in),"controller-reader").start();
                        break;
                    } else {out.println("WRONG CODE");s.close();}
                }
            }catch(Exception e){runOnUiThread(()->status.setText("Connection error: "+e.getMessage()));}
        },"tv-server").start();
    }
    void readControls(BufferedReader in){
        try{String s;while((s=in.readLine())!=null){control=s;}}catch(Exception ignored){ }
        paired=false;
    }
    void startGameOnTv(){
        if(server==null){showTvSetup();return;}
        game=new GameView(this); setContentView(game); game.setFocusable(true); game.requestFocus();
    }
    void showPhoneSetup(){
        LinearLayout l=base(); add(l,label("PHONE CONTROLLER",28),55);
        EditText ip=new EditText(this); ip.setSingleLine(); ip.setHint("TV IP address e.g. 192.168.1.10");
        ip.setTextColor(Color.WHITE); ip.setHintTextColor(Color.LTGRAY); add(l,ip,55);
        EditText code=new EditText(this); code.setSingleLine(); code.setHint("6-digit TV code"); code.setInputType(2);
        code.setTextColor(Color.WHITE); code.setHintTextColor(Color.LTGRAY); add(l,code,55);
        TextView msg=label("Enter the IP and code shown on your TV.",14); add(l,msg,45);
        Button connect=btn("CONNECT"); add(l,connect,55);
        connect.setOnClickListener(v->{
            String host=ip.getText().toString().trim(), pin=code.getText().toString().trim();
            msg.setText("Connecting…");
            new Thread(()->{
                try{
                    Socket s=new Socket(); s.connect(new InetSocketAddress(host,PORT),5000);
                    PrintWriter out=new PrintWriter(s.getOutputStream(),true);
                    BufferedReader in=new BufferedReader(new InputStreamReader(s.getInputStream()));
                    out.println(pin); String answer=in.readLine();
                    if("CONNECTED".equals(answer)){controller=s;toTv=out;runOnUiThread(()->showController());}
                    else {s.close();runOnUiThread(()->msg.setText("Incorrect code. Try again."));}
                }catch(Exception e){runOnUiThread(()->msg.setText("Could not connect. Check same Wi-Fi and TV IP."));}
            },"phone-connect").start();
        });
        Button back=btn("BACK"); add(l,back,45); back.setOnClickListener(v->showChoice());
        setContentView(l);
    }
    void send(String c){if(toTv!=null)new Thread(()->{toTv.println(c);},"send-control").start();}
    void showController(){
        LinearLayout l=base(); add(l,label("TURBO RACE  •  CONNECTED",22),50);
        LinearLayout row=new LinearLayout(this); row.setGravity(Gravity.CENTER);
        Button left=btn("◀"); Button right=btn("▶");
        row.addView(left,new LinearLayout.LayoutParams(0,dp(90),1)); row.addView(right,new LinearLayout.LayoutParams(0,dp(90),1));
        add(l,row,95);
        left.setOnTouchListener((v,e)->{if(e.getAction()==0)send("LEFT");else if(e.getAction()==1)send("GO");return true;});
        right.setOnTouchListener((v,e)->{if(e.getAction()==0)send("RIGHT");else if(e.getAction()==1)send("GO");return true;});
        LinearLayout row2=new LinearLayout(this); row2.setGravity(Gravity.CENTER);
        Button brake=btn("BRAKE"); Button gas=btn("ACCELERATE"); Button nitro=btn("NITRO");
        for(Button b:new Button[]{brake,gas,nitro})row2.addView(b,new LinearLayout.LayoutParams(0,dp(75),1));
        add(l,row2,80);
        brake.setOnTouchListener((v,e)->{send(e.getAction()==0?"BRAKE":"GO");return true;});
        gas.setOnTouchListener((v,e)->{send(e.getAction()==0?"GAS":"GO");return true;});
        nitro.setOnTouchListener((v,e)->{send(e.getAction()==0?"NITRO":"GO");return true;});
        add(l,label("Hold buttons to control the car.",13),35);
        setContentView(l);
    }
    @Override public boolean onKeyDown(int key,KeyEvent e){
        if(game!=null){if(key==KeyEvent.KEYCODE_DPAD_LEFT){control="LEFT";return true;}if(key==KeyEvent.KEYCODE_DPAD_RIGHT){control="RIGHT";return true;}if(key==KeyEvent.KEYCODE_DPAD_UP){control="GAS";return true;}if(key==KeyEvent.KEYCODE_DPAD_DOWN){control="BRAKE";return true;}if(key==KeyEvent.KEYCODE_BACK){game=null;showChoice();return true;}}
        return super.onKeyDown(key,e);
    }
    class GameView extends View {
        Paint p=new Paint(3); long last=System.currentTimeMillis(); float road=0, playerX=0; int score=0; Random rnd=new Random();
        GameView(Context c){super(c);setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
        void rect(Canvas c,int color,float a,float b,float d,float e){p.setColor(color);c.drawRect(a,b,d,e,p);}
        @Override protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight(); c.drawColor(Color.rgb(95,160,205));
            rect(c,Color.rgb(45,120,62),0,h*.38f,w,h);
            Path roadPath=new Path(); roadPath.moveTo(w*.42f,h*.30f);roadPath.lineTo(w*.58f,h*.30f);roadPath.lineTo(w*.91f,h);roadPath.lineTo(w*.09f,h);roadPath.close();
            p.setColor(Color.rgb(48,50,55));c.drawPath(roadPath,p);
            p.setColor(Color.WHITE);p.setStrokeWidth(5);
            c.drawLine(w*.42f,h*.30f,w*.20f,h,p);c.drawLine(w*.58f,h*.30f,w*.80f,h,p);
            road=(road+((control.equals("GAS")||control.equals("NITRO"))?14:7))%80;
            for(int i=0;i<7;i++){float y=h*.38f+((i*95+road*2)%(h*.75f));float x=w*.5f;rect(c,Color.WHITE,x-3,y,x+3,y+28);}
            if(control.equals("LEFT"))playerX=Math.max(-.28f,playerX-.025f);
            if(control.equals("RIGHT"))playerX=Math.min(.28f,playerX+.025f);
            if(control.equals("BRAKE"))speed=0; else speed=1;
            float cx=w*(.5f+playerX), cy=h*.77f;
            int carColor=new int[]{Color.RED,Color.CYAN,Color.YELLOW,Color.MAGENTA}[selectedCar];
            p.setColor(carColor); c.drawRoundRect(cx-w*.045f,cy-h*.12f,cx+w*.045f,cy+h*.04f,14,14,p);
            p.setColor(Color.BLACK);c.drawRect(cx-w*.035f,cy-h*.09f,cx+w*.035f,cy-h*.035f,p);
            p.setColor(Color.WHITE);p.setTextSize(24);c.drawText("TURBO RACE",25,38,p);
            p.setTextSize(18);c.drawText("TRACK: "+tracks[selectedTrack]+"   CAR: "+cars[selectedCar],25,67,p);
            c.drawText("SPEED "+(speed==0?0:180)+" km/h    SCORE "+(score++),25,96,p);
            postInvalidateDelayed(40);
        }
    }
}
