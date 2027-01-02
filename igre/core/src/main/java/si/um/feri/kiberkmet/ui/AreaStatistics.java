package si.um.feri.kiberkmet.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.graphics.*;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import java.util.List;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.math.Intersector;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.*;
import com.badlogic.gdx.scenes.scene2d.ui.*;
import com.badlogic.gdx.scenes.scene2d.utils.*;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.viewport.ScreenViewport;
import org.json.JSONObject;
import si.um.feri.kiberkmet.api.ParcelConditions;
import si.um.feri.kiberkmet.map.*;
import si.um.feri.kiberkmet.map.utils.*;
import si.um.feri.kiberkmet.regions.RegionLayer;
import si.um.feri.kiberkmet.tractor.field.Field;
import java.util.*;

public final class AreaStatistics implements Disposable {
    public final Stage stage=new Stage(new ScreenViewport());
    private final BitmapFont font=MapFonts.create(14);
    private final ShapeRenderer shapes=new ShapeRenderer();
    private final Texture texture;
    private final Table panel=new Table();
    private final Label stats;
    private final ZoomXY origin;
    private Vector2 start,end;
    private float[] ring;
    private boolean open;
    private double hectares;
    public final InputAdapter input = new InputAdapter() {
        private boolean dragging;
        private Vector3 point(int x,int y) { return camera.unproject(new Vector3(x,y,0)); }
        public boolean touchDown(int x,int y,int pointer,int button) {
            if(!open || pointer!=0 || button!=Input.Buttons.LEFT) return false;
            Vector3 p=point(x,y);dragging=down(p.x,p.y);return dragging;
        }
        public boolean touchDragged(int x,int y,int pointer) {
            if(!dragging)return false;Vector3 p=point(x,y);drag(p.x,p.y);return true;
        }
        public boolean touchUp(int x,int y,int pointer,int button) {
            if(!dragging)return false;Vector3 p=point(x,y);
            if(start.dst(p.x,p.y)<6*camera.zoom)start=null;else up(p.x,p.y);
            dragging=false;return true;
        }
    };
    private OrthographicCamera camera;

    public AreaStatistics(ZoomXY origin,OrthographicCamera camera){
        this.camera=camera;
        this.origin=origin;
        Pixmap p=new Pixmap(1,1,Pixmap.Format.RGBA8888);p.setColor(Color.WHITE);p.fill();
        texture=new Texture(p);p.dispose();
        TextureRegionDrawable white=new TextureRegionDrawable(texture);
        panel.setBackground(white.tint(Theme.PANEL));panel.pad(14);panel.defaults().left().width(278).padBottom(6);
        panel.add(new Label("STATISTIKA OBMOČJA",new Label.LabelStyle(font,Theme.ACCENT))).row();
        stats=new Label("",new Label.LabelStyle(font,Theme.TEXT));stats.setWrap(true);panel.add(stats).row();
        TextButton clear=new TextButton("Počisti",new TextButton.TextButtonStyle(white.tint(Theme.BUTTON),white.tint(Theme.HOVER),null,font));
        clear.addListener(new ClickListener(){public void clicked(InputEvent e,float x,float y){reset();}});
        panel.add(clear).height(32).padTop(6).row();panel.pack();panel.setPosition(16,86);panel.setVisible(false);
        panel.setTouchable(Touchable.enabled);
        panel.addListener(new InputListener(){public boolean touchDown(InputEvent e,float x,float y,int p,int b){return true;}});
        stage.addActor(panel);
    }
    public boolean open(){return open;}
    public boolean selected(){return ring!=null;}
    public void toggle(){open=!open;start=null;if(open){stats.setText("Povleci levi gumb miške po zemljevidu.\nB ali Esc prekliče risanje.");panel.pack();panel.setVisible(true);}else if(ring==null)panel.setVisible(false);}
    public boolean down(float x,float y){
        if(!open)return false;
        start=new Vector2(x,y);end=new Vector2(x,y);return true;
    }
    public void drag(float x,float y){if(start!=null)end.set(x,y);}
    public void up(float x,float y){
        if(start==null)return;end.set(x,y);
        float x0=Math.min(start.x,end.x),x1=Math.max(start.x,end.x),y0=Math.min(start.y,end.y),y1=Math.max(start.y,end.y);
        ring=new float[]{x0,y0,x1,y0,x1,y1,x0,y1};
        Geolocation a=MapRasterTiles.getGeolocation(x0,y0,origin.x,origin.y);
        Geolocation b=MapRasterTiles.getGeolocation(x1,y1,origin.x,origin.y);
        double south=Math.min(a.lat,b.lat),north=Math.max(a.lat,b.lat),west=Math.min(a.lng,b.lng),east=Math.max(a.lng,b.lng);
        hectares=Math.abs(Math.toRadians(east-west)*(Math.sin(Math.toRadians(north))-Math.sin(Math.toRadians(south))))
            *6371008.8*6371008.8/10000;
        start=null;open=false;
    }
    private boolean overlaps(float[] a){
        for(int i=0;i<a.length;i+=2)if(Intersector.isPointInPolygon(ring,0,ring.length,a[i],a[i+1]))return true;
        for(int i=0;i<ring.length;i+=2)if(Intersector.isPointInPolygon(a,0,a.length,ring[i],ring[i+1]))return true;
        for(int i=0;i<a.length;i+=2)for(int j=0;j<ring.length;j+=2){
            int ai=(i+2)%a.length,rj=(j+2)%ring.length;
            if(Intersector.intersectSegments(a[i],a[i+1],a[ai],a[ai+1],ring[j],ring[j+1],ring[rj],ring[rj+1],null))return true;
        }
        return false;
    }
    private boolean inside(float[] a){for(int i=0;i<a.length;i+=2)if(!Intersector.isPointInPolygon(ring,0,ring.length,a[i],a[i+1]))return false;return true;}
    public void update(List<? extends Land> lands){
        if(ring==null || open)return;
        Map<String,Integer> uses=new TreeMap<>();Map<String,Double> soils=new TreeMap<>();Map<String,Integer> soilN=new HashMap<>();
        int count=0;double parcelArea=0;
        for(Land land:lands){
            float[] shape=land.ring();
            if(land instanceof ParcelLayer.Parcel ? !((ParcelLayer.Parcel)land).intersects(ring) : !overlaps(shape))continue;
            count++;
            String use=land instanceof Field?"Njiva":((ParcelLayer.Parcel)land).data.optString("typeOfUse","Ostalo");
            uses.merge(use,1,Integer::sum);
            if(inside(shape)){
                double ha=land instanceof Field?((Field)land).hectares(origin.x,origin.y):((ParcelLayer.Parcel)land).data.optDouble("areaHectares");
                if(Double.isFinite(ha))parcelArea+=ha;
            }
            if(land instanceof ParcelLayer.Parcel){
                JSONObject a=((ParcelLayer.Parcel)land).data.optJSONObject("analysis");
                add(soils,soilN,"pH",ParcelConditions.mean(a==null?null:a.optJSONObject("chemicalProperties"),"phh2o")/10);
                add(soils,soilN,"Glina",ParcelConditions.mean(a==null?null:a.optJSONObject("physicalSoil"),"clay")/10);
                add(soils,soilN,"Pesek",ParcelConditions.mean(a==null?null:a.optJSONObject("physicalSoil"),"sand")/10);
            }
        }
        StringBuilder s=new StringBuilder(String.format(Locale.ROOT,"Označeno: %.2f ha\nZemljišča: %d\nPovršina celih zemljišč: %.2f ha\n",hectares,count,parcelArea));
        for(Map.Entry<String,Integer> e:uses.entrySet())s.append(e.getKey()).append(": ").append(e.getValue()).append("\n");
        s.append("Povprečje shranjenih analiz tal:\n");
        for(Map.Entry<String,Double> e:soils.entrySet())s.append(e.getKey()).append(": ").append(String.format(Locale.ROOT,"%.1f",e.getValue()/soilN.get(e.getKey()))).append(e.getKey().equals("pH")?"":" %").append(" (").append(soilN.get(e.getKey())).append(" analiz)\n");
        if(soils.isEmpty())s.append("Ni shranjenih analiz tal");
        s.append("\nUpoštevani so aktivni filtri.\nPovršina celih zemljišč izključuje delno zajeta.");
        stats.setText(s.toString());panel.pack();panel.setVisible(true);
    }
    private static void add(Map<String,Double> sums,Map<String,Integer> counts,String key,double value){
        if(Double.isFinite(value)){sums.merge(key,value,Double::sum);counts.merge(key,1,Integer::sum);}
    }
    public boolean contains(float x,float y){return ring!=null&&Intersector.isPointInPolygon(ring,0,ring.length,x,y);}
    public void render(OrthographicCamera camera){
        if(ring!=null){
            shapes.setProjectionMatrix(camera.combined);shapes.begin(ShapeRenderer.ShapeType.Filled);
            shapes.setColor(Theme.ACCENT);
            for(int i=0;i<ring.length;i+=2){int j=(i+2)%ring.length;shapes.rectLine(ring[i],ring[i+1],ring[j],ring[j+1],2*camera.zoom);}shapes.end();
        }
        if(start!=null&&end!=null){shapes.setProjectionMatrix(camera.combined);shapes.begin(ShapeRenderer.ShapeType.Line);shapes.setColor(Theme.ACCENT);shapes.rect(Math.min(start.x,end.x),Math.min(start.y,end.y),Math.abs(end.x-start.x),Math.abs(end.y-start.y));shapes.end();}
        if(open||ring!=null){stage.act();stage.draw();}
    }
    public void reset(){ring=null;open=false;start=null;panel.setVisible(false);}
    public void resize(int w,int h){stage.getViewport().update(w,h,true);panel.setPosition(16,86);}
    public void dispose(){stage.dispose();shapes.dispose();font.dispose();texture.dispose();}
}
