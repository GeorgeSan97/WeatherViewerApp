package fisei.uta.edu.ec.weatherviewerapp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.AsyncTask;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

class WeatherArrayAdapter extends ArrayAdapter<Weather> {

    private static class ViewHolder {
        ImageView conditionImageView;
        TextView dayTextView;
        TextView lowTextView;
        TextView hiTextView;
        TextView humidityTextView;
    }

    private final Map<String, Bitmap> bitmaps = new HashMap<>();

    public WeatherArrayAdapter(Context context, List<Weather> forecast) {
        super(context, -1, forecast);
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        Weather day = getItem(position);
        ViewHolder viewHolder;

        if (convertView == null) {
            viewHolder = new ViewHolder();
            LayoutInflater inflater = LayoutInflater.from(getContext());
            convertView = inflater.inflate(R.layout.list_item, parent, false);
            viewHolder.conditionImageView = convertView.findViewById(R.id.conditionImageView);
            viewHolder.dayTextView = convertView.findViewById(R.id.dayTextView);
            viewHolder.lowTextView = convertView.findViewById(R.id.lowTextView);
            viewHolder.hiTextView = convertView.findViewById(R.id.hiTextView);
            viewHolder.humidityTextView = convertView.findViewById(R.id.humidityTextView);
            convertView.setTag(viewHolder);
        } else {
            viewHolder = (ViewHolder) convertView.getTag();
        }

        if (day != null) {
            if (bitmaps.containsKey(day.iconURL)) {
                viewHolder.conditionImageView.setImageBitmap(bitmaps.get(day.iconURL));
            } else {
                // placeholder inmediato mientras carga
                viewHolder.conditionImageView.setImageResource(android.R.drawable.ic_menu_report_image);
                new LoadImageTask(viewHolder.conditionImageView).execute(day.iconURL);
            }

            Context context = getContext();
            viewHolder.dayTextView.setText(context.getString(R.string.day_description, day.dayOfWeek, day.description));
            viewHolder.lowTextView.setText(context.getString(R.string.low_temp, day.minTemp));
            viewHolder.hiTextView.setText(context.getString(R.string.high_temp, day.maxTemp));
            viewHolder.humidityTextView.setText(context.getString(R.string.humidity, day.humidity));
        }

        return convertView;
    }

    private class LoadImageTask extends AsyncTask<String, Void, Bitmap> {
        private final ImageView imageView;
        private String urlStr;

        public LoadImageTask(ImageView imageView) {
            this.imageView = imageView;
        }

        @Override
        protected Bitmap doInBackground(String... params) {
            urlStr = params[0];
            Bitmap bitmap = null;
            HttpURLConnection connection = null;
            try {
                String current = urlStr;
                int redirects = 0;
                while (redirects < 3) {
                    URL url = new URL(current);
                    connection = (HttpURLConnection) url.openConnection();
                    connection.setConnectTimeout(8000);
                    connection.setReadTimeout(8000);
                    connection.setInstanceFollowRedirects(false); // manejamos manualmente
                    connection.setRequestProperty("User-Agent", "WeatherViewer/1.0 (Android)");
                    int response = connection.getResponseCode();
                    if (response == HttpURLConnection.HTTP_OK) {
                        try (InputStream inputStream = connection.getInputStream()) {
                            bitmap = BitmapFactory.decodeStream(inputStream);
                            if (bitmap != null) {
                                bitmaps.put(urlStr, bitmap);
                            } else {
                                Log.e("WeatherViewer", "Bitmap decode returned null for URL=" + current);
                            }
                        }
                        break; // listo
                    } else if (response == HttpURLConnection.HTTP_MOVED_PERM || response == HttpURLConnection.HTTP_MOVED_TEMP) {
                        String loc = connection.getHeaderField("Location");
                        if (loc == null) {
                            Log.e("WeatherViewer", "Redirect without Location for URL=" + current);
                            break;
                        }
                        if (loc.startsWith("http://")) {
                            loc = loc.replaceFirst("http://", "https://");
                        }
                        Log.d("WeatherViewer", "Redirecting to " + loc);
                        current = loc;
                        redirects++;
                        // cerrar y repetir
                        connection.disconnect();
                        connection = null;
                    } else {
                        Log.e("WeatherViewer", "Image HTTP error " + response + " for URL=" + current);
                        break;
                    }
                }
            } catch (Exception e) {
                Log.e("WeatherViewer", "Image load failed for URL=" + urlStr + ": " + e.getMessage());
            } finally {
                if (connection != null) connection.disconnect();
            }
            return bitmap;
        }

        @Override
        protected void onPostExecute(Bitmap bitmap) {
            if (bitmap != null) {
                imageView.setImageBitmap(bitmap);
            } else {
                // placeholder en caso de error
                imageView.setImageResource(android.R.drawable.ic_menu_report_image);
            }
        }
    }
}
