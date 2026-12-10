package com.antu.callrecorder;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentUris;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.View;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private final List<Uri> uris = new ArrayList<>();
    private ArrayAdapter<String> names;
    private TextView status;
    private MediaPlayer player;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        SharedPreferences prefs = getSharedPreferences(RecorderService.PREFS, MODE_PRIVATE);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setFitsSystemWindows(true);
        int pad=(int)(16*getResources().getDisplayMetrics().density); root.setPadding(pad,pad,pad,pad);
        status=new TextView(this); root.addView(status);
        button(root,"১. পারমিশন দিন",v->requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO,Manifest.permission.READ_PHONE_STATE,Manifest.permission.POST_NOTIFICATIONS,Manifest.permission.READ_CONTACTS,Manifest.permission.READ_CALL_LOG},1));
        button(root,"২. Accessibility চালু করুন",v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        button(root,"৩. ব্যাটারি সীমাবদ্ধতা তুলে দিন",v->{ if(getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName())) Toast.makeText(this,"আগে থেকেই দেওয়া আছে",Toast.LENGTH_SHORT).show(); else startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,Uri.parse("package:"+getPackageName()))); });
        Switch auto=new Switch(this); auto.setText("অটো রেকর্ড"); auto.setChecked(prefs.getBoolean(RecorderService.KEY_AUTO,true)); auto.setOnCheckedChangeListener((b,on)->prefs.edit().putBoolean(RecorderService.KEY_AUTO,on).apply()); root.addView(auto);
        Spinner source=new Spinner(this); source.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"অডিও সোর্স: Voice recognition","অডিও সোর্স: Mic","অডিও সোর্স: Voice communication"})); source.setSelection(prefs.getInt(RecorderService.KEY_SOURCE,0));
        source.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){ public void onItemSelected(AdapterView<?> p,View v,int position,long id){prefs.edit().putInt(RecorderService.KEY_SOURCE,position).apply();} public void onNothingSelected(AdapterView<?> p){} }); root.addView(source);
        ListView list=new ListView(this); names=new ArrayAdapter<>(this,android.R.layout.simple_list_item_1); list.setAdapter(names); list.setOnItemClickListener((p,v,position,id)->actions(position)); root.addView(list,new LinearLayout.LayoutParams(-1,0,1)); setContentView(root);
    }
    private void button(LinearLayout root,String text,View.OnClickListener click){Button b=new Button(this);b.setText(text);b.setOnClickListener(click);root.addView(b);}
    @Override protected void onResume(){super.onResume();refresh();}
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){super.onRequestPermissionsResult(code,permissions,results);refresh();}
    private void refresh(){
        boolean mic=checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
        boolean phone=checkSelfPermission(Manifest.permission.READ_PHONE_STATE)==PackageManager.PERMISSION_GRANTED;
        RecorderService service=RecorderService.instance; if(service!=null)service.listen();
        status.setText(mic&&phone&&service!=null?"✅ প্রস্তুত। রেকর্ডিং শুনতে নিচের তালিকায় চাপুন।":"⚠️ সেটআপ বাকি: নিচের ধাপগুলো শেষ করুন।");
        uris.clear();names.clear();
        try(Cursor c=getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,new String[]{MediaStore.Audio.Media._ID,MediaStore.Audio.Media.DISPLAY_NAME},MediaStore.Audio.Media.RELATIVE_PATH+"=?",new String[]{RecorderService.FOLDER},MediaStore.Audio.Media.DATE_ADDED+" DESC")){
            while(c!=null&&c.moveToNext()){uris.add(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,c.getLong(0)));names.add(c.getString(1));}
        }
    }
    private void actions(int position){Uri uri=uris.get(position);new AlertDialog.Builder(this).setTitle(names.getItem(position)).setItems(new String[]{"শুনুন","শেয়ার","ডিলিট"},(d,w)->{if(w==0)play(uri);else if(w==1)share(uri);else confirmDelete(uri);}).show();}
    private void play(Uri uri){stopPlayer();player=MediaPlayer.create(this,uri);if(player==null){Toast.makeText(this,"ফাইলটি চালানো যাচ্ছে না",Toast.LENGTH_SHORT).show();return;}player.start();new AlertDialog.Builder(this).setMessage("চলছে…").setPositiveButton("বন্ধ করুন",null).setOnDismissListener(d->stopPlayer()).show();}
    private void share(Uri uri){Intent send=new Intent(Intent.ACTION_SEND).setType("audio/mp4").putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(Intent.createChooser(send,"শেয়ার"));}
    private void confirmDelete(Uri uri){new AlertDialog.Builder(this).setMessage("রেকর্ডিংটি ডিলিট করবেন?").setPositiveButton("ডিলিট",(d,w)->{getContentResolver().delete(uri,null,null);refresh();}).setNegativeButton("না",null).show();}
    private void stopPlayer(){if(player!=null){player.release();player=null;}}
    @Override protected void onStop(){stopPlayer();super.onStop();}
}