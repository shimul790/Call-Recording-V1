package com.antu.callrecorder;

import android.Manifest;
import android.accessibilityservice.AccessibilityService;
import android.app.*;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.database.Cursor;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.*;
import android.provider.CallLog;
import android.provider.ContactsContract;
import android.provider.MediaStore;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyManager;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class RecorderService extends AccessibilityService {
    static final String PREFS="prefs",KEY_AUTO="auto",KEY_SOURCE="source",FOLDER="Recordings/CallRecorder/";
    static final int[] SOURCES={MediaRecorder.AudioSource.VOICE_RECOGNITION,MediaRecorder.AudioSource.MIC,MediaRecorder.AudioSource.VOICE_COMMUNICATION};
    private static final String TAG="CallRecorder",CHANNEL="recording"; private static final int NOTIFICATION_ID=1;
    static RecorderService instance;
    private TelephonyManager telephony; private CallListener listener; private MediaRecorder recorder; private ParcelFileDescriptor file; private Uri uri; private long startedAt; private String stamp;
    private class CallListener extends TelephonyCallback implements TelephonyCallback.CallStateListener {
        @Override public void onCallStateChanged(int state){if(state==TelephonyManager.CALL_STATE_OFFHOOK)startRecording();else if(state==TelephonyManager.CALL_STATE_IDLE)stopRecording();}
    }
    @Override protected void onServiceConnected(){instance=this;getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CHANNEL,"Recording",NotificationManager.IMPORTANCE_LOW));listen();}
    void listen(){if(listener!=null||!granted(Manifest.permission.READ_PHONE_STATE))return;telephony=getSystemService(TelephonyManager.class);listener=new CallListener();telephony.registerTelephonyCallback(getMainExecutor(),listener);}
    private boolean granted(String p){return checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED;}
    private void startRecording(){
        SharedPreferences prefs=getSharedPreferences(PREFS,MODE_PRIVATE);
        if(recorder!=null||!prefs.getBoolean(KEY_AUTO,true)||!granted(Manifest.permission.RECORD_AUDIO))return;
        showNotification();int chosen=prefs.getInt(KEY_SOURCE,0);
        for(int i=0;i<SOURCES.length;i++)if(tryStart(SOURCES[(chosen+i)%SOURCES.length]))return;
        removeNotification();Toast.makeText(this,"রেকর্ডিং শুরু করা যায়নি",Toast.LENGTH_LONG).show();
    }
    private boolean tryStart(int source){
        try{
            startedAt=System.currentTimeMillis();stamp=new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss",Locale.US).format(new Date(startedAt));
            ContentValues values=new ContentValues();values.put(MediaStore.Audio.Media.DISPLAY_NAME,"Call_"+stamp+".m4a");values.put(MediaStore.Audio.Media.MIME_TYPE,"audio/mp4");values.put(MediaStore.Audio.Media.RELATIVE_PATH,FOLDER);values.put(MediaStore.Audio.Media.IS_PENDING,1);
            uri=getContentResolver().insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,values);file=getContentResolver().openFileDescriptor(uri,"w");
            recorder=new MediaRecorder(this);recorder.setAudioSource(source);recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);recorder.setAudioSamplingRate(44100);recorder.setAudioEncodingBitRate(96000);recorder.setOutputFile(file.getFileDescriptor());recorder.prepare();recorder.start();return true;
        }catch(Exception e){Log.w(TAG,"Audio source "+source+" failed",e);release(false);return false;}
    }
    private void stopRecording(){
        if(recorder==null)return;boolean ok=true;try{recorder.stop();}catch(RuntimeException e){ok=false;}
        Uri saved=uri;long since=startedAt;String time=stamp;release(ok);removeNotification();
        if(ok)new Handler(Looper.getMainLooper()).postDelayed(()->addCallerName(saved,since,time),2000);
    }
    private void addCallerName(Uri saved,long since,String time){
        if(!granted(Manifest.permission.READ_CALL_LOG))return;
        try{
            String number=null;
            try(Cursor c=getContentResolver().query(CallLog.Calls.CONTENT_URI,new String[]{CallLog.Calls.NUMBER},CallLog.Calls.DATE+">=?",new String[]{String.valueOf(since-120000)},CallLog.Calls.DATE+" DESC")){if(c!=null&&c.moveToFirst())number=c.getString(0);}
            if(number==null||number.isEmpty())return;String label=number;
            if(granted(Manifest.permission.READ_CONTACTS)){Uri lookup=Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI,Uri.encode(number));try(Cursor c=getContentResolver().query(lookup,new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst())label=c.getString(0);}}
            String safeLabel=label.replace("/", "_").replace("\\\\", "_").replace(":", "_").replace("*", "_").replace("?", "_").replace("\\\"", "_").replace("<", "_").replace(">", "_").replace("|", "_");\n            ContentValues values=new ContentValues();values.put(MediaStore.Audio.Media.DISPLAY_NAME,safeLabel+"_"+time+".m4a");getContentResolver().update(saved,values,null,null);
        }catch(Exception e){Log.w(TAG,"could not add caller name",e);}
    }
    private void release(boolean keep){
        if(recorder!=null){recorder.release();recorder=null;}try{if(file!=null)file.close();}catch(Exception e){Log.w(TAG,"close failed",e);}file=null;
        if(uri!=null){if(keep){ContentValues done=new ContentValues();done.put(MediaStore.Audio.Media.IS_PENDING,0);getContentResolver().update(uri,done,null,null);}else getContentResolver().delete(uri,null,null);uri=null;}
    }
    private void showNotification(){Notification n=new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.ic_mic).setContentTitle("কল রেকর্ড হচ্ছে").setOngoing(true).build();try{startForeground(NOTIFICATION_ID,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);}catch(Exception e){Log.w(TAG,"foreground start refused",e);getSystemService(NotificationManager.class).notify(NOTIFICATION_ID,n);}}
    private void removeNotification(){stopForeground(STOP_FOREGROUND_REMOVE);getSystemService(NotificationManager.class).cancel(NOTIFICATION_ID);}
    @Override public void onDestroy(){stopRecording();if(listener!=null)telephony.unregisterTelephonyCallback(listener);listener=null;instance=null;super.onDestroy();}
    @Override public void onAccessibilityEvent(AccessibilityEvent event){}
    @Override public void onInterrupt(){}
}