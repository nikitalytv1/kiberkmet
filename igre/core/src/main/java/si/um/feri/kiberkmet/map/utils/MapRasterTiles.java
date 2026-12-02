package si.um.feri.kiberkmet.map.utils;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.math.Vector2;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;

import si.um.feri.kiberkmet.map.Keys;

public class MapRasterTiles {
    //Mapbox
    //https://docs.mapbox.com/api/maps/raster-tiles/
    /*static String mapServiceUrl = "https://api.mapbox.com/v4/";
    static String token = "?access_token=" + Keys.MAPBOX;
    static String tilesetId = "mapbox.satellite";
    static String format = "@2x.jpg90";*/

    //Geoapify
    //https://www.geoapify.com/get-started-with-maps-api
    static String mapServiceUrl = "https://maps.geoapify.com/v1/tile/";
    static String token = "?&apiKey=" + Keys.GEOAPIFY;
    static String tilesetId = "klokantech-basic";
    static String format = "@2x.png";

    // predpomnilnik ploščic v domači mapi uporabnika (~/.kiberkmet/tiles/...)
    static final String CACHE_DIR = ".kiberkmet/tiles/";

    //@2x in format means it returns higher DPI version of the image and the image size is 512px (otherwise it is 256px)
    final static public int TILE_SIZE = 512;

    static final int CONNECT_TIMEOUT_MS = 5000;
    static final int READ_TIMEOUT_MS = 10000;

    /**
     * Get raster tile based on zoom and tile number.
     *
     * @param zoom
     * @param x
     * @param y
     * @return
     * @throws IOException
     */
    public static Texture getRasterTile(int zoom, int x, int y) throws IOException {
        return getTexture(getRasterTileBytes(zoom, x, y));
    }

    /**
     * Vrne surove podatke ploščice (iz predpomnilnika ali z interneta).
     * Ne uporablja OpenGL, zato se lahko kliče v ozadju; varno za več niti hkrati.
     */
    public static byte[] getRasterTileBytes(int zoom, int x, int y) throws IOException {
        FileHandle cached = cachedTile(zoom, x, y);
        if (cached.exists()) {
            return cached.readBytes();                        // z diska
        }
        URL url = new URL(mapServiceUrl + tilesetId + "/" + zoom + "/" + x + "/" + y + format + token);
        byte[] bytes = fetchTile(url).toByteArray();          // z interneta
        // najprej v začasno datoteko, da ob prekinitvi v predpomnilniku ne ostane pokvarjena ploščica
        FileHandle tmp = cached.sibling(cached.name() + "." + Thread.currentThread().getId() + ".tmp");
        tmp.writeBytes(bytes, false);
        tmp.moveTo(cached);                                   // shrani za naslednjič
        return bytes;
    }

    /** Izbriše ploščico iz predpomnilnika (npr. če je pokvarjena). */
    public static void deleteCachedTile(int zoom, int x, int y) {
        cachedTile(zoom, x, y).delete();
    }

    private static FileHandle cachedTile(int zoom, int x, int y) {
        return Gdx.files.external(CACHE_DIR + tilesetId + "/" + zoom + "/" + x + "/" + y + ".png");
    }

    /**
     * Get raster tile based on zoom and tile number.
     *
     * @param zoomXY string should be in format zoom/x/y
     * @return
     * @throws IOException
     */
    public static Texture getRasterTile(String zoomXY) throws IOException {
        URL url = new URL(mapServiceUrl + tilesetId + "/" + zoomXY + format + token);
        ByteArrayOutputStream bis = fetchTile(url);
        return getTexture(bis.toByteArray());
    }

    /**
     * Get raster tile based on zoom and tile number.
     *
     * @param zoomXY
     * @return
     * @throws IOException
     */
    public static Texture getRasterTile(ZoomXY zoomXY) throws IOException {
        URL url = new URL(mapServiceUrl + tilesetId + "/" + zoomXY.toString() + format + token);
        ByteArrayOutputStream bis = fetchTile(url);
        return getTexture(bis.toByteArray());
    }

    /**
     * Returns tiles for the area of size * size of provided center tile.
     *
     * @param zoomXY center tile
     * @param size
     * @return
     * @throws IOException
     */
    public static Texture[] getRasterTileZone(ZoomXY zoomXY, int size) throws IOException {
        Texture[] array = new Texture[size * size];
        int[] factorY = new int[size * size]; //if size is 3 {-1, -1, -1, 0, 0, 0, 1, 1, 1};
        int[] factorX = new int[size * size]; //if size is 3 {-1, 0, 1, -1, 0, 1, -1, 0, 1};

        int value = (size - 1) / -2;
        for (int i = 0; i < size; i++) {
            for (int j = 0; j < size; j++) {
                factorY[i * size + j] = value;
                factorX[i + j * size] = value;
            }
            value++;
        }

        for (int i = 0; i < size * size; i++) {
            array[i] = getRasterTile(zoomXY.zoom, zoomXY.x + factorX[i], zoomXY.y + factorY[i]);
            System.out.println(zoomXY.zoom + "/" + (zoomXY.x + factorX[i]) + "/" + (zoomXY.y + factorY[i]));
        }
        return array;
    }

    /**
     * Gets tile from provided URL and returns it as ByteArrayOutputStream.
     *
     * @param url
     * @return
     * @throws IOException
     */
    public static ByteArrayOutputStream fetchTile(URL url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        // brez omejitve bi obviseli prenos trajno zasedel nit za nalaganje
        connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
        connection.setReadTimeout(READ_TIMEOUT_MS);
        try {
            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                // brez polnega URL-ja, ker vsebuje API ključ
                throw new IOException("HTTP " + code + " pri prenosu " + url.getPath());
            }
            ByteArrayOutputStream bis = new ByteArrayOutputStream();
            try (InputStream is = connection.getInputStream()) {
                byte[] bytebuff = new byte[4096];
                int n;
                while ((n = is.read(bytebuff)) != -1) {
                    bis.write(bytebuff, 0, n);
                }
            }
            return bis;
        } finally {
            connection.disconnect();
        }
    }

    /**
     * Converts byte[] to Texture. Must be called on the OpenGL (render) thread.
     *
     * @param array
     * @return
     */
    public static Texture getTexture(byte[] array) {
        Pixmap pixmap = new Pixmap(array, 0, array.length);
        try {
            return new Texture(pixmap);   // podatki se naložijo na GPU, Pixmap ni več potreben
        } finally {
            pixmap.dispose();
        }
    }

    //https://wiki.openstreetmap.org/wiki/Slippy_map_tilenames#Java

    /**
     * It converts to tile number based on the geolocation (latitude and longitude) and zoom
     *
     * @param lat  latitude
     * @param lon  longitude
     * @param zoom
     * @return
     */
    public static ZoomXY getTileNumber(final double lat, final double lon, final int zoom) {
        int xtile = (int) Math.floor((lon + 180) / 360 * (1 << zoom));
        int ytile = (int) Math.floor((1 - Math.log(Math.tan(Math.toRadians(lat)) + 1 / Math.cos(Math.toRadians(lat))) / Math.PI) / 2 * (1 << zoom));
        if (xtile < 0)
            xtile = 0;
        if (xtile >= (1 << zoom))
            xtile = ((1 << zoom) - 1);
        if (ytile < 0)
            ytile = 0;
        if (ytile >= (1 << zoom))
            ytile = ((1 << zoom) - 1);
        return new ZoomXY(zoom, xtile, ytile);
    }

    //https://www.maptiler.com/google-maps-coordinates-tile-bounds-projection/#15/15.63/46.56
    //https://gis.stackexchange.com/questions/17278/calculate-lat-lon-bounds-for-individual-tile-generated-from-gdal2tiles
    public static double tile2long(int tileNumberX, int zoom) {
        return (tileNumberX / Math.pow(2, zoom) * 360 - 180);
    }

    public static double tile2lat(int tileNumberY, int zoom) {

        double n = Math.PI - 2 * Math.PI * tileNumberY / Math.pow(2, zoom);
        return (180 / Math.PI * Math.atan(0.5 * (Math.exp(n) - Math.exp(-n))));
    }

    public static double[] project(double lat, double lng, int tileSize) {
        double siny = Math.sin((lat * Math.PI) / 180);

        // Truncating to 0.9999 effectively limits latitude to 89.189. This is
        // about a third of a tile past the edge of the world tile.
        siny = Math.min(Math.max(siny, -0.9999), 0.9999);

        return new double[]{
                tileSize * (0.5 + lng / 360),
                tileSize * (0.5 - Math.log((1 + siny) / (1 - siny)) / (4 * Math.PI))
        };
    }

    /**
     * Converts geolocation to pixel position.
     *
     * @param lat        latitude
     * @param lng        longitude
     * @param tileSize
     * @param zoom
     * @param beginTileX x (tile number) of top left tile
     * @param beginTileY y (tile number) of top left tile
     * @param height     viewport height
     * @return
     */
    public static Vector2 getPixelPosition(double lat, double lng, int tileSize, int zoom, int beginTileX, int beginTileY, int height) {
        double[] worldCoordinate = project(lat, lng, tileSize);
        // Scale to fit our image
        double scale = Math.pow(2, zoom);

        // Apply scale to world coordinates to get image coordinates
        return new Vector2(
                (int) (Math.floor(worldCoordinate[0] * scale) - (beginTileX * tileSize)),
                height - (int) (Math.floor(worldCoordinate[1] * scale) - (beginTileY * tileSize) - 1)
        );
    }

    public static Vector2 getPixelPosition(double lat, double lng, int beginTileX, int beginTileY) {
        double[] worldCoordinate = project(lat, lng, MapRasterTiles.TILE_SIZE);
        // Scale to fit our image
        double scale = Math.pow(2, Constants.ZOOM);

        // Brez zaokroževanja na cele piksle: pri največji povečavi je en piksel osnovnega nivoja
        // na zaslonu velik več sto pikslov, zato bi zaokroževanje premaknilo markerje za ~150 m.
        // Enaka formula kot pri postavitvi ploščic v TileManager.
        return new Vector2(
                (float) (worldCoordinate[0] * scale - (double) beginTileX * MapRasterTiles.TILE_SIZE),
                (float) (Constants.MAP_HEIGHT - (worldCoordinate[1] * scale - (double) beginTileY * MapRasterTiles.TILE_SIZE))
        );
    }

    /**
     * Obratno od {@link #getPixelPosition(double, double, int, int)}: piksli osnovnega nivoja
     * (os y navzgor) v zemljepisno širino in dolžino (Web Mercator).
     */
    public static Geolocation getGeolocation(float x, float y, int beginTileX, int beginTileY) {
        double scale = Math.pow(2, Constants.ZOOM);
        double worldX = (x + (double) beginTileX * MapRasterTiles.TILE_SIZE) / scale;
        double worldY = (Constants.MAP_HEIGHT - y + (double) beginTileY * MapRasterTiles.TILE_SIZE) / scale;
        double lng = worldX / MapRasterTiles.TILE_SIZE * 360 - 180;
        // project(): worldY = TILE_SIZE * (0.5 - ln((1+s)/(1-s)) / (4*PI)), s = sin(lat)
        double k = 4 * Math.PI * (0.5 - worldY / MapRasterTiles.TILE_SIZE);
        double lat = Math.toDegrees(Math.asin(Math.tanh(k / 2)));
        return new Geolocation(lat, lng);
    }

    public static Geolocation[][] fetchPath(Geolocation[] geolocations){
        // Example coordinates (longitude, latitude)
        double[][] coordinatesArray = {
                {-122.42, 37.78}, // San Francisco
                {-121.89, 37.33}, // San Jose
                {-122.08, 37.39}  // Palo Alto
        };

        double[][] coordinates = new double[geolocations.length][2];
        for(int i=0; i<geolocations.length; i++){
            coordinates[i] = new double[]{geolocations[i].lat, geolocations[i].lng};
        }

        try {
            return getRouteFromCoordinates(coordinates);
        } catch (Exception e) {
            e.printStackTrace();
        }

        return null;
    }

    public static Geolocation[][] getRouteFromCoordinates(double[][] coordinates) throws Exception {
        // Build the coordinates string for the URL
        StringBuilder coordinatesPath = new StringBuilder();
        for (int i = 0; i < coordinates.length; i++) {
            coordinatesPath.append(coordinates[i][0]).append(",").append(coordinates[i][1]);
            if (i < coordinates.length - 1) coordinatesPath.append("|");
        }

        // Construct the URL
        String urlString = "https://api.geoapify.com/v1/routing?waypoints=" + coordinatesPath.toString() +
                "&mode=" + "drive" + "&apiKey=" + Keys.GEOAPIFY;

        // Open connection
        URL url = new URL(urlString);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setRequestMethod("GET");

        // Check the response code
        if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
            throw new RuntimeException("Failed : HTTP error code : " + connection.getResponseCode());
        }

        // Read the response
        BufferedReader in = new BufferedReader(new InputStreamReader(connection.getInputStream()));
        String inputLine;
        StringBuilder response = new StringBuilder();

        while ((inputLine = in.readLine()) != null) {
            response.append(inputLine);
        }
        in.close();

        Geolocation[][] geolocations;

        // Parse the JSON response
        JSONObject jsonResponse = new JSONObject(response.toString());
        JSONArray features = jsonResponse.getJSONArray("features");
        if (features.length() > 0) {
            JSONObject geometry = features.getJSONObject(0).getJSONObject("geometry");
            JSONArray coordinatesArray = geometry.getJSONArray("coordinates");

            geolocations = new Geolocation[coordinatesArray.length()][];
            // Print each coordinate in the path
            for (int i = 0; i < coordinatesArray.length(); i++) {
                JSONArray coord = coordinatesArray.getJSONArray(i);

                Geolocation[] geol = new Geolocation[coord.length()];
                for (int j = 0; j < coord.length(); j++) {
                    JSONArray c = coord.getJSONArray(j);
                    double lon = c.getDouble(0);
                    double lat = c.getDouble(1);
                    System.out.println("Longitude: " + lon + ", Latitude: " + lat);
                    geol[j] = new Geolocation(lat, lon);
                }
                geolocations[i] = geol;
            }

            return geolocations;
        } else {
            return null;
        }
    }
}
