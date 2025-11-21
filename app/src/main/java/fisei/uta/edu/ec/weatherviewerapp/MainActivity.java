package fisei.uta.edu.ec.weatherviewerapp;

import android.content.Context;
import android.os.AsyncTask;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ListView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.snackbar.Snackbar;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private final List<Weather> weatherList = new ArrayList<>();
    private WeatherArrayAdapter weatherArrayAdapter;
    private ListView weatherListView;
    private String lastErrorMessage = null;
    private static final String TAG = "WeatherViewer";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        weatherListView = findViewById(R.id.weatherListView);
        weatherArrayAdapter = new WeatherArrayAdapter(this, weatherList);
        weatherListView.setAdapter(weatherArrayAdapter);

        FloatingActionButton fab = findViewById(R.id.fab);
        fab.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                EditText locationEditText = findViewById(R.id.locationEditText);
                URL url = createURL(locationEditText.getText().toString());
                if (url != null) {
                    dismissKeyboard(locationEditText);
                    new GetWeatherTask().execute(url);
                } else {
                    Snackbar.make(findViewById(R.id.coordinatorLayout),
                            R.string.invalid_url, Snackbar.LENGTH_LONG).show();
                }
            }
        });
    }

    private void dismissKeyboard(View view) {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
        }
    }

    private URL createURL(String city) {
        String apiKey = getString(R.string.api_key).trim();
        String baseUrl = getString(R.string.web_service_url);
        try {
            String urlString = baseUrl + URLEncoder.encode(city, "UTF-8") +
                    "&units=imperial&appid=" + apiKey;
            String redacted = urlString.replaceAll("appid=[^&]+", "appid=****");
            Log.d(TAG, "Request URL: " + redacted);
            if (apiKey.length() >= 8) {
                String hint = apiKey.substring(0, 4) + "..." + apiKey.substring(apiKey.length() - 4);
                Log.d(TAG, "Using API key (partial): " + hint);
            } else {
                Log.d(TAG, "Using API key length=" + apiKey.length());
            }
            return new URL(urlString);
        } catch (Exception e) {
            e.printStackTrace();
        }
        return null;
    }

    private class GetWeatherTask extends AsyncTask<URL, Void, JSONObject> {
        @Override
        protected JSONObject doInBackground(URL... params) {
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) params[0].openConnection();
                int response = connection.getResponseCode();
                Log.d(TAG, "HTTP response code: " + response);
                if (response == HttpURLConnection.HTTP_OK) {
                    StringBuilder builder = new StringBuilder();
                    try (BufferedReader reader = new BufferedReader(
                            new InputStreamReader(connection.getInputStream()))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            builder.append(line);
                        }
                    } catch (IOException e) {
                        lastErrorMessage = getString(R.string.read_error);
                        e.printStackTrace();
                    }
                    return new JSONObject(builder.toString());
                } else {
                    // Try to read error response for diagnostics (e.g., 401 invalid API key)
                    try (BufferedReader errReader = new BufferedReader(
                            new InputStreamReader(connection.getErrorStream()))) {
                        StringBuilder err = new StringBuilder();
                        String line;
                        while (errReader != null && (line = errReader.readLine()) != null) {
                            err.append(line);
                        }
                        lastErrorMessage = "HTTP " + response + ": " + err.toString();
                        Log.d(TAG, "HTTP error body: " + err.toString());
                    } catch (Exception ex) {
                        lastErrorMessage = getString(R.string.connect_error) + " (HTTP " + response + ")";
                        Log.d(TAG, "HTTP error without body. Code=" + response);
                    }
                }
            } catch (Exception e) {
                lastErrorMessage = getString(R.string.connect_error);
                Log.d(TAG, "Request failed: " + e.getMessage());
                e.printStackTrace();
            } finally {
                if (connection != null) connection.disconnect();
            }
            return null;
        }

        @Override
        protected void onPostExecute(JSONObject weather) {
            if (weather != null) {
                convertJSONtoArrayList(weather);
                weatherArrayAdapter.notifyDataSetChanged();
                weatherListView.smoothScrollToPosition(0);
            } else {
                if (lastErrorMessage == null || lastErrorMessage.trim().isEmpty()) {
                    lastErrorMessage = getString(R.string.connect_error);
                }
                Snackbar.make(findViewById(R.id.coordinatorLayout), lastErrorMessage, Snackbar.LENGTH_LONG).show();
            }
        }
    }

    private void convertJSONtoArrayList(JSONObject forecast) {
        weatherList.clear();
        try {
            JSONArray list = forecast.getJSONArray("list");

            class Agg {
                long dayTs; // representative timestamp for the day
                double min = Double.POSITIVE_INFINITY;
                double max = Double.NEGATIVE_INFINITY;
                double humiditySum = 0;
                int count = 0;
                String description = null;
                String icon = null;
            }

            Map<String, Agg> byDay = new LinkedHashMap<>(); // preserves order
            SimpleDateFormat keyFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

            for (int i = 0; i < list.length(); ++i) {
                JSONObject item = list.getJSONObject(i);
                long dt = item.getLong("dt");
                JSONObject main = item.getJSONObject("main");
                double tmin = main.getDouble("temp_min");
                double tmax = main.getDouble("temp_max");
                double hum = main.getDouble("humidity");
                JSONObject wx = item.getJSONArray("weather").getJSONObject(0);
                String desc = wx.getString("description");
                String icon = wx.getString("icon");

                String key = keyFmt.format(new Date(dt * 1000));
                Agg agg = byDay.get(key);
                if (agg == null) {
                    agg = new Agg();
                    agg.dayTs = dt;
                    agg.description = desc;
                    agg.icon = icon;
                    byDay.put(key, agg);
                }
                if (tmin < agg.min) agg.min = tmin;
                if (tmax > agg.max) agg.max = tmax;
                agg.humiditySum += hum;
                agg.count += 1;
            }

            for (Map.Entry<String, Agg> e : byDay.entrySet()) {
                Agg a = e.getValue();
                double avgHum = a.count > 0 ? (a.humiditySum / a.count) : 0;
                weatherList.add(new Weather(
                        a.dayTs,
                        a.min,
                        a.max,
                        avgHum,
                        a.description != null ? a.description : "",
                        a.icon != null ? a.icon : "01d"
                ));
            }
        } catch (JSONException e) {
            e.printStackTrace();
            lastErrorMessage = "Parse error: " + e.getMessage();
            Snackbar.make(findViewById(R.id.coordinatorLayout), lastErrorMessage, Snackbar.LENGTH_LONG).show();
        }
    }
}