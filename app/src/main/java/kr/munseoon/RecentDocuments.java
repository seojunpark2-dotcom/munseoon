package kr.munseoon;

import android.content.*;
import android.net.Uri;
import java.util.*;
import org.json.*;

final class RecentDocuments {
    static final class Item {
        final Uri uri;
        final String name,ext;

        Item(Uri uri,String name,String ext){
            this.uri=uri; this.name=name; this.ext=ext;
        }
    }

    private final SharedPreferences prefs;
    private final ContentResolver resolver;

    RecentDocuments(Context context,SharedPreferences prefs){
        this.prefs=prefs;
        resolver=context.getContentResolver();
    }

    List<Item> list(){
        List<Item> entries=new ArrayList<>();
        try{
            JSONArray data=new JSONArray(prefs.getString("files","[]"));
            for(int i=0;i<data.length();i++){
                JSONArray row=data.getJSONArray(i);
                entries.add(new Item(Uri.parse(row.getString(0)),row.getString(1),row.getString(2)));
            }
        }catch(JSONException e){
            android.util.Log.w("Munseoon","Read history: "+e.getClass().getSimpleName());
        }
        return entries;
    }

    void add(Uri uri,String name,String ext){
        List<Item> items=list();
        items.removeIf(item->item.uri.equals(uri));
        items.add(0,new Item(uri,name,ext));
        if(items.size()>10)release(items.remove(items.size()-1).uri);
        save(items);
    }

    void remove(Uri uri){
        List<Item> items=list();
        if(items.removeIf(item->item.uri.equals(uri))){
            save(items);
            release(uri);
        }
    }

    private void release(Uri uri){
        try{ resolver.releasePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION); }
        catch(SecurityException e){
            android.util.Log.i("Munseoon","Release read grant: "+e.getClass().getSimpleName());
        }
    }

    private void save(List<Item> items){
        JSONArray data=new JSONArray();
        for(Item item:items)data.put(new JSONArray().put(item.uri.toString()).put(item.name).put(item.ext));
        prefs.edit().putString("files",data.toString()).apply();
    }
}
