package com.archos.mediacenter.video.home;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.archos.mediacenter.video.R;

import java.io.File;

/** Settings screen: choose folders to leave out of the library. */
public class ExcludedFoldersActivity extends AppCompatActivity {

    private LinearLayout mList;

    private final ActivityResultLauncher<Uri> mPicker =
            registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), this::onFolderPicked);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(R.style.ArchosThemeBlackNoActionBar);
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(HomeViews.BACKGROUND);
        root.setFitsSystemWindows(true);
        int pad = HomeViews.dp(this, 16);
        root.setPadding(pad, pad, pad, pad);

        root.addView(HomeViews.text(this, getString(R.string.home_excluded_folders), 22, true));
        root.addView(HomeViews.text(this, getString(R.string.home_excluded_folders_help), 14, false));

        Button add = new Button(this);
        add.setText(R.string.home_add_folder);
        add.setOnClickListener(v -> {
            try {
                mPicker.launch(null);
            } catch (ActivityNotFoundException e) {
                Toast.makeText(this, R.string.error, Toast.LENGTH_SHORT).show();
            }
        });
        root.addView(add);

        mList = new LinearLayout(this);
        mList.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(mList);
        root.addView(scroll);

        setContentView(root);
        showFolders();
    }

    private void showFolders() {
        mList.removeAllViews();
        for (ExcludedFolders.Entry entry : ExcludedFolders.list(this)) {
            TextView row = HomeViews.text(this, entry.path, 16, false);
            row.setPadding(0, HomeViews.dp(this, 14), 0, HomeViews.dp(this, 14));
            row.setOnClickListener(v -> confirmRemove(entry));
            mList.addView(row);
        }
        if (mList.getChildCount() == 0) {
            View empty = HomeViews.text(this, getString(R.string.home_no_excluded_folders), 14, false);
            mList.addView(empty);
        }
    }

    private void confirmRemove(ExcludedFolders.Entry entry) {
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.home_include_again, entry.path))
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    ExcludedFolders.remove(this, entry);
                    showFolders();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void onFolderPicked(Uri tree) {
        if (tree == null) return;
        File folder = toFile(tree);
        if (folder == null) {
            Toast.makeText(this, R.string.home_folder_unsupported, Toast.LENGTH_LONG).show();
            return;
        }
        if (!ExcludedFolders.add(this, folder)) {
            Toast.makeText(this, R.string.error, Toast.LENGTH_SHORT).show();
        }
        showFolders();
    }

    /** Only folders on the phone or a memory card have a path that the library can match. */
    private static File toFile(Uri tree) {
        if (!"com.android.externalstorage.documents".equals(tree.getAuthority())) return null;
        String[] parts = DocumentsContract.getTreeDocumentId(tree).split(":", 2);
        // Excluding a whole storage volume would empty the library.
        if (parts.length < 2 || parts[1].isEmpty()) return null;
        File base = "primary".equals(parts[0])
                ? Environment.getExternalStorageDirectory()
                : new File("/storage", parts[0]);
        return new File(base, parts[1]);
    }
}
