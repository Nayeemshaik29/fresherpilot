package in.noscambro.demo;

import android.os.Bundle;

import androidx.activity.OnBackPressedCallback;

import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {

	@Override
	public void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		// Back goes to the previous screen of the app, and leaves the app from the first one.
		getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
			@Override
			public void handleOnBackPressed() {
				if (getBridge().getWebView().canGoBack()) {
					getBridge().getWebView().goBack();
				}
				else {
					moveTaskToBack(true);
				}
			}
		});
	}

}
