/*
 * Copyright (C) 2014-2024 Arpit Khurana <arpitkh96@gmail.com>, Vishal Nehra <vishalmeham2@gmail.com>,
 * Emmanuel Messulam<emmanuelbendavid@gmail.com>, Raymond Lai <airwave209gt at gmail.com> and Contributors.
 *
 * This file is part of Amaze File Manager.
 *
 * Amaze File Manager is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.amaze.filemanager.ui.views.drawer;

import static com.amaze.filemanager.filesystem.ftp.NetCopyClientConnectionPool.FTPS_URI_PREFIX;
import static com.amaze.filemanager.filesystem.ftp.NetCopyClientConnectionPool.FTP_URI_PREFIX;
import static com.amaze.filemanager.filesystem.ftp.NetCopyClientConnectionPool.SSH_URI_PREFIX;
import static com.amaze.filemanager.ui.fragments.preferencefragments.PreferencesConstants.PREFERENCE_SHOW_SIDEBAR_FOLDERS;
import static com.amaze.filemanager.ui.fragments.preferencefragments.PreferencesConstants.PREFERENCE_SHOW_SIDEBAR_QUICKACCESSES;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.amaze.filemanager.BuildConfig;
import com.amaze.filemanager.R;
import com.amaze.filemanager.adapters.data.StorageDirectoryParcelable;
import com.amaze.filemanager.application.AppConfig;
import com.amaze.filemanager.database.CloudHandler;
import com.amaze.filemanager.fileoperations.filesystem.OpenMode;
import com.amaze.filemanager.fileoperations.filesystem.usb.SingletonUsbOtg;
import com.amaze.filemanager.filesystem.HybridFile;
import com.amaze.filemanager.filesystem.RootHelper;
import com.amaze.filemanager.filesystem.cloud.CloudUtil;
import com.amaze.filemanager.filesystem.files.FileUtils;
import com.amaze.filemanager.ui.activities.MainActivity;
import com.amaze.filemanager.ui.activities.PreferencesActivity;
import com.amaze.filemanager.ui.dialogs.GeneralDialogCreation;
import com.amaze.filemanager.ui.fragments.AppsListFragment;
import com.amaze.filemanager.ui.fragments.CloudSheetFragment;
import com.amaze.filemanager.ui.fragments.FtpServerFragment;
import com.amaze.filemanager.ui.fragments.MainFragment;
import com.amaze.filemanager.ui.fragments.preferencefragments.QuickAccessesPrefsFragment;
import com.amaze.filemanager.ui.theme.AppTheme;
import com.amaze.filemanager.ui.theme.BsBlackTheme;
import com.amaze.filemanager.utils.BookSorter;
import com.amaze.filemanager.utils.DataUtils;
import com.amaze.filemanager.utils.OTGUtil;
import com.amaze.filemanager.utils.ScreenUtils;
import com.amaze.filemanager.utils.TinyDB;
import com.amaze.filemanager.utils.UsbDrive;
import com.amaze.filemanager.utils.Utils;
import com.cloudrail.si.interfaces.CloudStorage;
import com.cloudrail.si.services.Box;
import com.cloudrail.si.services.Dropbox;
import com.cloudrail.si.services.GoogleDrive;
import com.cloudrail.si.services.OneDrive;
import com.google.android.material.internal.NavigationMenuItemView;
import com.google.android.material.navigation.NavigationView;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Build;
import android.text.SpannableString;
import android.text.TextUtils;
import android.text.format.Formatter;
import android.text.style.RelativeSizeSpan;
import android.text.style.TextAppearanceSpan;
import android.util.SparseIntArray;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.ColorInt;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.view.menu.MenuBuilder;
import androidx.appcompat.view.menu.MenuView;
import androidx.appcompat.widget.AppCompatImageButton;
import androidx.core.graphics.ColorUtils;
import androidx.core.widget.ImageViewCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.FragmentTransaction;
import androidx.legacy.app.ActionBarDrawerToggle;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;

public class Drawer implements NavigationView.OnNavigationItemSelectedListener {

  private static final Logger LOG = LoggerFactory.getLogger(Drawer.class);

  /** BS Files: every row is in one menu group, so the menu adds no separators of its own. */
  private static final int MENU_GROUP = 0;

  /** BS Files: kinds of rows, which decide what a long-press or a row's button does. */
  private static final int STORAGE_ROW = 0,
      SERVER_ROW = 1,
      CLOUD_ROW = 2,
      BOOKMARK_ROW = 3,
      OTHER_ROW = 4,
      SECTION_TITLE_ROW = 5;

  /** BS Files: the collapsible sections, in order. */
  private static final int STORAGE_SECTION = 0,
      NETWORK_SECTION = 1,
      BOOKMARKS_SECTION = 2,
      TYPE_SECTION = 3,
      TOOLS_SECTION = 4;

  /** Names the collapsed state of each section is saved under. */
  private static final String[] SECTION_KEYS = {"storage", "network", "bookmarks", "type", "tools"};

  private static final String PREFERENCE_SECTION_COLLAPSED = "drawer_section_collapsed_";

  @NonNull private final MainActivity mainActivity;
  private DataUtils dataUtils;

  private ActionViewStateManager actionViewStateManager;
  private volatile int phoneStorageCount =
      0; // number of storage available (internal/external/otg etc)
  private boolean isDrawerLocked = false;
  private FragmentTransaction pending_fragmentTransaction;
  private PendingPath pendingPath;
  private String firstPath = null, secondPath = null;

  private DrawerLayout mDrawerLayout;
  private ActionBarDrawerToggle mDrawerToggle;
  private CustomNavigationView navView;
  private View drawerHeaderLayout;

  /** Tablet is defined as 'width > 720dp' */
  private boolean isOnTablet = false;

  /** BS Files: kind and section of each row, by menu item id. */
  private final SparseIntArray rowKinds = new SparseIntArray();

  private final SparseIntArray rowSections = new SparseIntArray();

  /** Section that rows added by {@link #addNewItem} go in. */
  private int currentSection = STORAGE_SECTION;

  @ColorInt private int idleColor;

  /** Section names are white on dark themes; null keeps the usual row color. */
  @Nullable private ColorStateList sectionTitleTextColor;

  @ColorInt private int chevronColor;
  private int sectionIconSize;

  public Drawer(MainActivity mainActivity) {
    this.mainActivity = mainActivity;
    dataUtils = DataUtils.getInstance();

    drawerHeaderLayout = mainActivity.getLayoutInflater().inflate(R.layout.drawerheader, null);
    addStatusBarGapAboveHeader();
    /*drawerHeaderView.setOnLongClickListener(
    v -> {
      Intent intent1;
      if (SDK_INT < Build.VERSION_CODES.KITKAT) {
        intent1 = new Intent();
        intent1.setAction(Intent.ACTION_GET_CONTENT);
      } else {
        intent1 = new Intent(Intent.ACTION_OPEN_DOCUMENT);
      }
      intent1.addCategory(Intent.CATEGORY_OPENABLE);
      intent1.setType("image/*");
      mainActivity.startActivityForResult(intent1, image_selector_request_code);
      return false;
    });*/

    navView = mainActivity.findViewById(R.id.navigation);

    // set width of drawer in portrait to follow material guidelines
    /*if(!Utils.isDeviceInLandScape(mainActivity)){
        setNavViewDimension(navView);
    }*/

    navView.setNavigationItemSelectedListener(this);

    int accentColor = mainActivity.getAccent();

    boolean bsBlack = BsBlackTheme.isActive(mainActivity);
    boolean lightTheme = mainActivity.getAppTheme().equals(AppTheme.LIGHT);
    if (lightTheme) {
      idleColor = mainActivity.getResources().getColor(R.color.item_light_theme);
    } else if (bsBlack) {
      idleColor = BsBlackTheme.TEXT_SECONDARY;
    } else {
      idleColor = Color.WHITE;
    }
    if (!lightTheme) sectionTitleTextColor = ColorStateList.valueOf(Color.WHITE);

    actionViewStateManager = new ActionViewStateManager(idleColor, accentColor);

    ColorStateList drawerColors =
        new ColorStateList(
            new int[][] {
              new int[] {android.R.attr.state_checked},
              new int[] {android.R.attr.state_enabled},
              new int[] {android.R.attr.state_pressed},
              new int[] {android.R.attr.state_focused},
              new int[] {android.R.attr.state_pressed}
            },
            new int[] {accentColor, idleColor, idleColor, idleColor, idleColor});

    navView.setItemTextColor(drawerColors);
    navView.setItemIconTintList(drawerColors);

    @ColorInt int drawerBackground, sectionTitleColor, dividerColor;
    if (bsBlack) {
      drawerBackground = BsBlackTheme.DRAWER;
      sectionTitleColor = BsBlackTheme.DRAWER_SECTION_TITLE;
      dividerColor = BsBlackTheme.DRAWER_DIVIDER;
      chevronColor = BsBlackTheme.DRAWER_CHEVRON;
    } else {
      if (mainActivity.getAppTheme().equals(AppTheme.DARK)) {
        drawerBackground = Utils.getColor(mainActivity, R.color.holo_dark_background);
      } else if (mainActivity.getAppTheme().equals(AppTheme.BLACK)) {
        drawerBackground = Utils.getColor(mainActivity, android.R.color.black);
      } else {
        drawerBackground = Color.WHITE;
      }
      // Same steps as BS Black's: titles a shade lighter than the rows on dark themes, darker on
      // light, and the lines a bit more
      int shade = lightTheme ? Color.BLACK : Color.WHITE;
      sectionTitleColor =
          ColorUtils.compositeColors(ColorUtils.setAlphaComponent(shade, 0x07), drawerBackground);
      dividerColor =
          ColorUtils.compositeColors(ColorUtils.setAlphaComponent(shade, 0x15), drawerBackground);
      chevronColor = idleColor;
    }
    navView.setBackgroundColor(drawerBackground);
    sectionIconSize =
        mainActivity.getResources().getDimensionPixelSize(R.dimen.drawer_section_icon_size);

    setupMenuList(sectionTitleColor, dividerColor);
    setupFooter(sectionTitleColor, dividerColor);

    mDrawerLayout = mainActivity.findViewById(R.id.drawer_layout);
    // mDrawerLayout.setStatusBarBackgroundColor(Color.parseColor((currentTab==1 ? skinTwo :
    // skin)));
    // drawerHeaderParent.setBackgroundColor(Color.parseColor((currentTab==1 ? skinTwo : skin)));
    if (mainActivity.findViewById(R.id.tab_frame) != null) {
      isOnTablet = true;
      mDrawerLayout.setScrimColor(Color.TRANSPARENT);
    }
    navView.addHeaderView(drawerHeaderLayout);

    if (!isOnTablet) {
      mDrawerToggle =
          new ActionBarDrawerToggle(
              mainActivity, /* host Activity */
              mDrawerLayout, /* DrawerLayout object */
              R.drawable.ic_drawer_l, /* nav drawer image to replace 'Up' caret */
              R.string.drawer_open, /* "open drawer" description for accessibility */
              R.string.drawer_close /* "close drawer" description for accessibility */) {
            public void onDrawerClosed(View view) {
              Drawer.this.onDrawerClosed();
            }

            public void onDrawerOpened(View drawerView) {
              // title.setText("Amaze File Manager");
              // creates call to onPrepareOptionsMenu()
            }
          };
      mDrawerLayout.setDrawerListener(mDrawerToggle);
      mainActivity.getSupportActionBar().setHomeAsUpIndicator(R.drawable.ic_drawer_l);
      mainActivity.getSupportActionBar().setDisplayHomeAsUpEnabled(true);
      mainActivity.getSupportActionBar().setHomeButtonEnabled(true);
      mDrawerToggle.syncState();
    }
  }

  private void setNavViewDimension(CustomNavigationView navView) {
    int screenWidth = AppConfig.getInstance().getScreenUtils().getScreenWidthInDp();
    int desiredWidthInDp = screenWidth - ScreenUtils.TOOLBAR_HEIGHT_IN_DP;
    int desiredWidthInPx = AppConfig.getInstance().getScreenUtils().convertDbToPx(desiredWidthInDp);

    navView.setLayoutParams(
        new DrawerLayout.LayoutParams(
            desiredWidthInPx, LinearLayout.LayoutParams.MATCH_PARENT, Gravity.START));
  }

  /** Refactors lock mode based on orientation */
  public void refactorDrawerLockMode() {
    if (mainActivity.findViewById(R.id.tab_frame) != null) {
      isOnTablet = true;
      mDrawerLayout.setScrimColor(Color.TRANSPARENT);
      open();
      lock(DrawerLayout.LOCK_MODE_LOCKED_OPEN);
    } else {
      // Keep the drawer as the user left it when coming back to the app
      unlockIfNotOnTablet();
    }
  }

  /** BS Files: "USB" until the drive is opened, then the name the drive reports. */
  private String usbDriveLabel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
        && SingletonUsbOtg.getInstance().getUsbOtgRoot() != null) {
      String deviceName = UsbDrive.deviceName(mainActivity);
      if (!TextUtils.isEmpty(deviceName)) return deviceName;
    }
    return "USB";
  }

  @SuppressLint("RestrictedApi")
  public void refreshDrawer() {
    MenuBuilder menu = (MenuBuilder) navView.getMenu();
    // Update the list once at the end instead of after every row
    menu.stopDispatchingItemsChanged();
    menu.clear();
    rowKinds.clear();
    rowSections.clear();
    actionViewStateManager.deselectCurrentActionView();

    int order = 0;
    addSectionTitle(
        menu,
        STORAGE_SECTION,
        order++,
        R.string.drawer_section_storage,
        R.drawable.ic_section_storage_24dp);
    ArrayList<StorageDirectoryParcelable> storageDirectories = mainActivity.getStorageDirectories();
    ArrayList<String> storageDirectoryPaths = new ArrayList<>();
    phoneStorageCount = 0;
    for (StorageDirectoryParcelable storageDirectory : storageDirectories) {
      String file = storageDirectory.path;
      File f = new File(file);
      String name = storageDirectory.name;
      int icon = storageDirectory.iconRes;

      HybridFile hybridFile = new HybridFile(OpenMode.UNKNOWN, file);
      hybridFile.generateMode(mainActivity);

      long totalSpace = hybridFile.getTotal(mainActivity);
      long freeSpace = hybridFile.getUsableSpace();

      storageDirectoryPaths.add(file);

      if (file.contains(OTGUtil.PREFIX_OTG) || file.startsWith(OTGUtil.PREFIX_MEDIA_REMOVABLE)) {
        addNewItem(
            menu,
            STORAGE_ROW,
            order++,
            usbDriveLabel(),
            new MenuMetadata(file, false),
            R.drawable.ic_usb_white_24dp,
            R.drawable.ic_show_chart_black_24dp,
            Formatter.formatFileSize(mainActivity, freeSpace),
            Formatter.formatFileSize(mainActivity, totalSpace));
        continue;
      }

      if (f.isDirectory() || f.canExecute()) {
        addNewItem(
            menu,
            STORAGE_ROW,
            order++,
            name,
            new MenuMetadata(file, false),
            icon,
            R.drawable.ic_show_chart_black_24dp,
            Formatter.formatFileSize(mainActivity, freeSpace),
            Formatter.formatFileSize(mainActivity, totalSpace));
        if (phoneStorageCount == 0) firstPath = file;
        else if (phoneStorageCount == 1) secondPath = file;

        phoneStorageCount++;
      }
    }
    dataUtils.setStorages(storageDirectoryPaths);

    addSectionTitle(
        menu,
        NETWORK_SECTION,
        order++,
        R.string.drawer_section_network,
        R.drawable.ic_section_network_24dp);
    if (dataUtils.getServers().size() > 0) {
      Collections.sort(dataUtils.getServers(), new BookSorter());
      synchronized (dataUtils.getServers()) {
        for (String[] file : dataUtils.getServers()) {
          addNewItem(
              menu,
              SERVER_ROW,
              order++,
              file[0],
              new MenuMetadata(file[1], false),
              R.drawable.ic_dns_white_24dp,
              null);
        }
      }
    }

    ArrayList<String[]> accountAuthenticationList = new ArrayList<>();

    if (CloudSheetFragment.isCloudProviderAvailable(mainActivity)) {
      for (CloudStorage cloudStorage : dataUtils.getAccounts()) {
        @DrawableRes int deleteIcon = R.drawable.ic_delete_grey_24dp;

        if (cloudStorage instanceof Dropbox) {
          addNewItem(
              menu,
              CLOUD_ROW,
              order++,
              CloudHandler.CLOUD_NAME_DROPBOX,
              new MenuMetadata(CloudHandler.CLOUD_PREFIX_DROPBOX + "/", false),
              R.drawable.ic_dropbox_white_24dp,
              deleteIcon);

          accountAuthenticationList.add(
              new String[] {
                CloudHandler.CLOUD_NAME_DROPBOX, CloudHandler.CLOUD_PREFIX_DROPBOX + "/",
              });
        } else if (cloudStorage instanceof Box) {
          addNewItem(
              menu,
              CLOUD_ROW,
              order++,
              CloudHandler.CLOUD_NAME_BOX,
              new MenuMetadata(CloudHandler.CLOUD_PREFIX_BOX + "/", false),
              R.drawable.ic_box_white_24dp,
              deleteIcon);

          accountAuthenticationList.add(
              new String[] {
                CloudHandler.CLOUD_NAME_BOX, CloudHandler.CLOUD_PREFIX_BOX + "/",
              });
        } else if (cloudStorage instanceof OneDrive) {
          addNewItem(
              menu,
              CLOUD_ROW,
              order++,
              CloudHandler.CLOUD_NAME_ONE_DRIVE,
              new MenuMetadata(CloudHandler.CLOUD_PREFIX_ONE_DRIVE + "/", false),
              R.drawable.ic_onedrive_white_24dp,
              deleteIcon);

          accountAuthenticationList.add(
              new String[] {
                CloudHandler.CLOUD_NAME_ONE_DRIVE, CloudHandler.CLOUD_PREFIX_ONE_DRIVE + "/",
              });
        } else if (cloudStorage instanceof GoogleDrive) {
          addNewItem(
              menu,
              CLOUD_ROW,
              order++,
              CloudHandler.CLOUD_NAME_GOOGLE_DRIVE,
              new MenuMetadata(CloudHandler.CLOUD_PREFIX_GOOGLE_DRIVE + "/", false),
              R.drawable.ic_google_drive_white_24dp,
              deleteIcon);

          accountAuthenticationList.add(
              new String[] {
                CloudHandler.CLOUD_NAME_GOOGLE_DRIVE, CloudHandler.CLOUD_PREFIX_GOOGLE_DRIVE + "/",
              });
        }
      }
      Collections.sort(accountAuthenticationList, new BookSorter());
    }

    addNewItem(
        menu,
        OTHER_ROW,
        order++,
        R.string.ftp,
        new MenuMetadata(
            () -> {
              FragmentTransaction transaction2 =
                  mainActivity.getSupportFragmentManager().beginTransaction();
              transaction2.replace(R.id.content_frame, new FtpServerFragment());
              mainActivity
                  .getAppbar()
                  .getAppbarLayout()
                  .animate()
                  .translationY(0)
                  .setInterpolator(new DecelerateInterpolator(2))
                  .start();
              pending_fragmentTransaction = transaction2;
              if (!isDrawerLocked) close();
              else onDrawerClosed();
            }),
        R.drawable.ic_ftp_white_24dp,
        null);

    if (mainActivity.getBoolean(PREFERENCE_SHOW_SIDEBAR_FOLDERS)) {
      if (dataUtils.getBooks().size() > 0) {

        Collections.sort(dataUtils.getBooks(), new BookSorter());

        addSectionTitle(
            menu,
            BOOKMARKS_SECTION,
            order++,
            R.string.drawer_section_bookmarks,
            R.drawable.ic_section_bookmarks_24dp);
        synchronized (dataUtils.getBooks()) {
          for (String[] file : dataUtils.getBooks()) {
            addNewItem(
                menu,
                BOOKMARK_ROW,
                order++,
                file[0],
                new MenuMetadata(file[1], false),
                R.drawable.ic_folder_white_24dp,
                null);
          }
        }
      }
    }

    Boolean[] quickAccessPref =
        TinyDB.getBooleanArray(
            mainActivity.getPrefs(),
            QuickAccessesPrefsFragment.KEY,
            QuickAccessesPrefsFragment.Companion.getDEFAULT());
    boolean showQuickAccesses = mainActivity.getBoolean(PREFERENCE_SHOW_SIDEBAR_QUICKACCESSES);

    if (showQuickAccesses
        && (quickAccessPref[2]
            || quickAccessPref[3]
            || quickAccessPref[4]
            || quickAccessPref[5]
            || quickAccessPref[6])) {
      addSectionTitle(
          menu,
          TYPE_SECTION,
          order++,
          R.string.drawer_section_type,
          R.drawable.ic_section_type_24dp);
      if (quickAccessPref[2]) {
        addNewItem(
            menu,
            OTHER_ROW,
            order++,
            R.string.images,
            new MenuMetadata("0", true),
            R.drawable.ic_photo_library_white_24dp,
            null);
      }
      if (quickAccessPref[3]) {
        addNewItem(
            menu,
            OTHER_ROW,
            order++,
            R.string.videos,
            new MenuMetadata("1", true),
            R.drawable.ic_video_library_white_24dp,
            null);
      }
      if (quickAccessPref[4]) {
        addNewItem(
            menu,
            OTHER_ROW,
            order++,
            R.string.audio,
            new MenuMetadata("2", true),
            R.drawable.ic_library_music_white_24dp,
            null);
      }
      if (quickAccessPref[5]) {
        addNewItem(
            menu,
            OTHER_ROW,
            order++,
            R.string.documents,
            new MenuMetadata("3", true),
            R.drawable.ic_library_books_white_24dp,
            null);
      }
      if (quickAccessPref[6]) {
        addNewItem(
            menu,
            OTHER_ROW,
            order++,
            R.string.apks,
            new MenuMetadata("4", true),
            R.drawable.ic_apk_library_white_24dp,
            null);
      }
    }

    addSectionTitle(
        menu,
        TOOLS_SECTION,
        order++,
        R.string.drawer_section_tools,
        R.drawable.ic_section_tools_24dp);
    if (showQuickAccesses && quickAccessPref[0]) {
      addNewItem(
          menu,
          OTHER_ROW,
          order++,
          R.string.quick,
          new MenuMetadata("5", true),
          R.drawable.ic_history_white_24dp,
          null);
    }
    if (showQuickAccesses && quickAccessPref[1]) {
      addNewItem(
          menu,
          OTHER_ROW,
          order++,
          R.string.recent,
          new MenuMetadata("6", true),
          R.drawable.ic_hourglass_white_24dp,
          null);
    }

    // initially load trash bin items with "7" but ones listed they're referred as
    // @link{OpenMode.TRASH_BIN}
    addNewItem(
        menu,
        OTHER_ROW,
        order++,
        R.string.trash_bin,
        new MenuMetadata("7", true),
        R.drawable.round_delete_outline_24,
        null);

    addNewItem(
        menu,
        OTHER_ROW,
        order++,
        R.string.drawer_apps,
        new MenuMetadata(
            () -> {
              FragmentTransaction transaction2 =
                  mainActivity.getSupportFragmentManager().beginTransaction();
              transaction2.replace(R.id.content_frame, new AppsListFragment());
              mainActivity
                  .getAppbar()
                  .getAppbarLayout()
                  .animate()
                  .translationY(0)
                  .setInterpolator(new DecelerateInterpolator(2))
                  .start();
              pending_fragmentTransaction = transaction2;
              if (!isDrawerLocked) close();
              else onDrawerClosed();
            }),
        R.drawable.ic_apps_white_24dp,
        null);

    for (int i = 0; i < navView.getMenu().size(); i++) {
      navView.getMenu().getItem(i).setEnabled(true);
    }

    menu.setGroupCheckable(MENU_GROUP, true, true);

    MenuItem item = navView.getSelected();
    if (item != null) {
      item.setChecked(true);
      actionViewStateManager.selectActionView(item);
    }
    menu.startDispatchingItemsChanged();
  }

  /** BS Files: adds a section's title row. Tapping anywhere on it collapses or expands it. */
  private void addSectionTitle(
      @NonNull Menu menu, int section, int order, @StringRes int title, @DrawableRes int glyph) {
    currentSection = section;

    MenuItem item =
        menu.add(MENU_GROUP, order, order, title)
            .setIcon(new SectionIconDrawable(mainActivity, glyph, sectionIconSize));
    rowKinds.put(order, SECTION_TITLE_ROW);
    rowSections.put(order, section);

    DrawerViewModel model = new ViewModelProvider(mainActivity).get(DrawerViewModel.class);
    // The menu ignores list changes while a tap is handled, so toggle right after it
    model.putDrawerMetadata(
        item, new MenuMetadata(() -> navView.post(() -> toggleSection(section))));

    item.setActionView(R.layout.layout_draweractionview);
    AppCompatImageButton chevron = item.getActionView().findViewById(R.id.imageButton);
    // Taps on the chevron go to the row
    chevron.setClickable(false);
    chevron.setFocusable(false);
    chevron.setBackground(null);
    chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    chevron.setColorFilter(chevronColor);
    setChevron(chevron, isSectionCollapsed(section));
  }

  private static void setChevron(@NonNull AppCompatImageButton chevron, boolean collapsed) {
    chevron.setImageResource(
        collapsed
            ? R.drawable.ic_keyboard_arrow_down_white
            : R.drawable.ic_keyboard_arrow_up_white);
  }

  private boolean isSectionCollapsed(int section) {
    return mainActivity
        .getPrefs()
        .getBoolean(PREFERENCE_SECTION_COLLAPSED + SECTION_KEYS[section], false);
  }

  /** BS Files: shows or hides a section's rows and remembers it across launches. */
  @SuppressLint("RestrictedApi")
  private void toggleSection(int section) {
    boolean collapse = !isSectionCollapsed(section);
    mainActivity
        .getPrefs()
        .edit()
        .putBoolean(PREFERENCE_SECTION_COLLAPSED + SECTION_KEYS[section], collapse)
        .apply();

    MenuBuilder menu = (MenuBuilder) navView.getMenu();
    menu.stopDispatchingItemsChanged();
    for (int i = 0; i < menu.size(); i++) {
      MenuItem item = menu.getItem(i);
      int id = item.getItemId();
      if (rowSections.get(id, -1) != section) continue;
      if (isSectionTitle(item)) {
        setChevron((AppCompatImageButton) item.getActionView(), collapse);
      } else {
        item.setVisible(!collapse);
      }
    }
    menu.startDispatchingItemsChanged();
  }

  private boolean isSectionTitle(@NonNull MenuItem item) {
    return rowKinds.get(item.getItemId(), OTHER_ROW) == SECTION_TITLE_ROW;
  }

  /** The drawer draws behind the status bar, so the header starts just below it. */
  private void addStatusBarGapAboveHeader() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
      return;
    }
    int statusBarHeightId =
        mainActivity.getResources().getIdentifier("status_bar_height", "dimen", "android");
    if (statusBarHeightId == 0) {
      return;
    }
    View header = drawerHeaderLayout.findViewById(R.id.drawer_header_parent);
    ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) header.getLayoutParams();
    params.topMargin = mainActivity.getResources().getDimensionPixelSize(statusBarHeightId);
    header.setLayoutParams(params);
  }

  public void focusNavigationView() {
    navView.requestFocus();
  }

  private void addNewItem(
      Menu menu,
      int kind,
      int order,
      @StringRes int text,
      MenuMetadata meta,
      @DrawableRes int icon,
      @DrawableRes Integer actionViewIcon) {
    addNewItem(
        menu, kind, order, mainActivity.getString(text), meta, icon, actionViewIcon, null, null);
  }

  private void addNewItem(
      Menu menu,
      int kind,
      int order,
      String text,
      MenuMetadata meta,
      @DrawableRes int icon,
      @DrawableRes Integer actionViewIcon) {
    addNewItem(menu, kind, order, text, meta, icon, actionViewIcon, null, null);
  }

  /**
   * @param kind {@link #STORAGE_ROW}, {@link #SERVER_ROW}, {@link #CLOUD_ROW}, {@link
   *     #BOOKMARK_ROW} or {@link #OTHER_ROW}. The row goes in the section of the last title added.
   */
  private void addNewItem(
      @NonNull Menu menu,
      int kind,
      int order,
      String text,
      @NonNull MenuMetadata meta,
      @DrawableRes int icon,
      @DrawableRes Integer actionViewIcon,
      @Nullable String freeSpace,
      @Nullable String totalSpace) {
    if (BuildConfig.DEBUG && menu.findItem(order) != null)
      throw new IllegalStateException("Item already id exists: " + order);

    MenuItem item = null;

    if (freeSpace != null && totalSpace != null)
      item =
          menu.add(MENU_GROUP, order, order, getSpannableText(text, freeSpace, totalSpace))
              .setIcon(icon);
    else item = menu.add(MENU_GROUP, order, order, text).setIcon(icon);

    rowKinds.put(order, kind);
    rowSections.put(order, currentSection);
    item.setVisible(!isSectionCollapsed(currentSection));

    if (TextUtils.isEmpty(meta.path)) {
      DrawerViewModel model = new ViewModelProvider(mainActivity).get(DrawerViewModel.class);
      model.putDrawerMetadata(item, meta);
    } else {
      boolean success = dataUtils.putDrawerPath(item, meta.path);
      if (success) {
        DrawerViewModel model = new ViewModelProvider(mainActivity).get(DrawerViewModel.class);
        model.putDrawerMetadata(item, meta);
      }
    }

    if (actionViewIcon != null) {
      item.setActionView(R.layout.layout_draweractionview);

      AppCompatImageButton imageView = item.getActionView().findViewById(R.id.imageButton);
      imageView.setImageResource(actionViewIcon);
      if (!mainActivity.getAppTheme().equals(AppTheme.LIGHT)) {
        imageView.setColorFilter(Color.WHITE);
      }

      MenuItem finalItem = item;
      item.getActionView().setOnClickListener((view) -> onNavigationItemActionClick(finalItem));
    }
  }

  /**
   * Long-press a bookmark or server in the drawer to edit it. BS Files: section title rows are
   * shaded and their names sit closer to the icon.
   */
  private void setupMenuList(@ColorInt int sectionTitleColor, @ColorInt int dividerColor) {
    int titleIconPadding =
        mainActivity
            .getResources()
            .getDimensionPixelSize(R.dimen.drawer_section_title_icon_padding);
    int dividerHeight =
        mainActivity.getResources().getDimensionPixelSize(R.dimen.drawer_section_line_height);
    for (int i = 0; i < navView.getChildCount(); i++) {
      View child = navView.getChildAt(i);
      if (child instanceof RecyclerView) {
        ((RecyclerView) child)
            .addItemDecoration(
                new SectionTitleDecoration(sectionTitleColor, dividerColor, dividerHeight));
        ((RecyclerView) child)
            .addOnChildAttachStateChangeListener(
                new RecyclerView.OnChildAttachStateChangeListener() {
                  @SuppressLint("RestrictedApi")
                  @Override
                  public void onChildViewAttachedToWindow(@NonNull View view) {
                    if (view instanceof MenuView.ItemView) {
                      view.setOnLongClickListener(editLongClickListener);
                      // Rows are set up again each time they're shown, so redo this every time
                      MenuItem item = ((MenuView.ItemView) view).getItemData();
                      if (item != null
                          && isSectionTitle(item)
                          && view instanceof NavigationMenuItemView) {
                        NavigationMenuItemView title = (NavigationMenuItemView) view;
                        title.setIconPadding(titleIconPadding);
                        if (sectionTitleTextColor != null) {
                          title.setTextColor(sectionTitleTextColor);
                        }
                      }
                    }
                  }

                  @Override
                  public void onChildViewDetachedFromWindow(@NonNull View view) {}
                });
      }
    }
  }

  @SuppressLint("RestrictedApi")
  private final View.OnLongClickListener editLongClickListener =
      view -> {
        MenuItem item = ((MenuView.ItemView) view).getItemData();
        if (item == null) return false;
        int kind = rowKinds.get(item.getItemId(), OTHER_ROW);
        if (kind != SERVER_ROW && kind != BOOKMARK_ROW) return false;
        onNavigationItemActionClick(item);
        return true;
      };

  /**
   * BS Files: paints section title rows a lighter gray, with a line along their bottom that lines
   * up with the blue circle's left edge and stops as far from the right.
   */
  private final class SectionTitleDecoration extends RecyclerView.ItemDecoration {
    private final Paint titlePaint = new Paint();
    private final Paint dividerPaint = new Paint();
    private final int dividerHeight;

    SectionTitleDecoration(
        @ColorInt int sectionTitleColor, @ColorInt int dividerColor, int dividerHeight) {
      titlePaint.setColor(sectionTitleColor);
      dividerPaint.setColor(dividerColor);
      this.dividerHeight = dividerHeight;
    }

    @SuppressLint("RestrictedApi")
    @Override
    public void onDraw(
        @NonNull Canvas canvas, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
      for (int i = 0; i < parent.getChildCount(); i++) {
        View child = parent.getChildAt(i);
        if (!(child instanceof MenuView.ItemView)) continue;
        MenuItem item = ((MenuView.ItemView) child).getItemData();
        if (item == null || !isSectionTitle(item)) continue;
        float top = child.getTop() + child.getTranslationY();
        float bottom = child.getBottom() + child.getTranslationY();
        canvas.drawRect(child.getLeft(), top, child.getRight(), bottom, titlePaint);
        canvas.drawRect(
            child.getLeft() + child.getPaddingLeft(),
            bottom - dividerHeight,
            child.getRight() - child.getPaddingRight(),
            bottom,
            dividerPaint);
      }
    }
  }

  /**
   * BS Files: Settings is pinned under the list, which scrolls above it. It has the section titles'
   * lighter gray.
   */
  private void setupFooter(@ColorInt int background, @ColorInt int dividerColor) {
    Resources res = mainActivity.getResources();
    View footer = mainActivity.getLayoutInflater().inflate(R.layout.drawer_footer, navView, false);

    footer.setBackgroundColor(background);
    footer.findViewById(R.id.drawer_footer_divider).setBackgroundColor(dividerColor);

    ImageView icon = footer.findViewById(R.id.drawer_footer_settings_icon);
    ImageViewCompat.setImageTintList(icon, ColorStateList.valueOf(idleColor));
    TextView text = footer.findViewById(R.id.drawer_footer_settings_text);
    text.setTextColor(idleColor);

    footer
        .findViewById(R.id.drawer_footer_settings)
        .setOnClickListener(
            v -> {
              Intent in = new Intent(mainActivity, PreferencesActivity.class);
              mainActivity.startActivity(in);
              mainActivity.finish();
            });

    navView.setFooter(
        footer,
        res.getDimensionPixelSize(R.dimen.drawer_footer_line_height)
            + res.getDimensionPixelSize(R.dimen.drawer_footer_row_height));
  }

  public void closeIfNotLocked() {
    if (!isLocked()) {
      close();
    }
  }

  public boolean isLocked() {
    return isDrawerLocked;
  }

  public boolean isOnTablet() {
    return isOnTablet;
  }

  public boolean isOpen() {
    return mDrawerLayout.isDrawerOpen(navView);
  }

  public void open() {
    mDrawerLayout.openDrawer(navView);
  }

  public void close() {
    mDrawerLayout.closeDrawer(navView);
  }

  public void onDrawerClosed() {
    if (pending_fragmentTransaction != null) {
      pending_fragmentTransaction.commit();
      pending_fragmentTransaction = null;
    }

    if (pendingPath != null) {
      HybridFile hFile = new HybridFile(OpenMode.UNKNOWN, pendingPath.getPath());
      hFile.generateMode(mainActivity);
      if (hFile.isSimpleFile()) {
        FileUtils.openFile(new File(pendingPath.getPath()), mainActivity, mainActivity.getPrefs());
        resetPendingPath();
        return;
      }

      MainFragment mainFragment = mainActivity.getCurrentMainFragment();
      if (mainFragment != null) {
        mainFragment.loadlist(pendingPath.getPath(), false, OpenMode.UNKNOWN, false);
        // Set if the FAB should be hidden when displaying the pendingPath
        mainFragment.setHideFab(pendingPath.getHideFabInMainFragment());
        resetPendingPath();
      } else {
        mainActivity.goToMain(pendingPath.getPath(), pendingPath.getHideFabInMainFragment());
        resetPendingPath();
        return;
      }
    }
    mainActivity.supportInvalidateOptionsMenu();
  }

  @Override
  public boolean onNavigationItemSelected(@NonNull MenuItem item) {
    // Tapped items aren't highlighted
    actionViewStateManager.deselectCurrentActionView();

    DrawerViewModel model = new ViewModelProvider(mainActivity).get(DrawerViewModel.class);
    String title = item.getTitle().toString();
    MenuMetadata meta = model.getDrawerMetadata(item);

    switch (meta.type) {
      case MenuMetadata.ITEM_ENTRY:
        if (dataUtils.containsBooks(new String[] {title, meta.path}) != -1) {
          FileUtils.checkForPath(mainActivity, meta.path, mainActivity.isRootExplorer());
        }

        if (dataUtils.getAccounts().size() > 0
            && (meta.path.startsWith(CloudHandler.CLOUD_PREFIX_BOX)
                || meta.path.startsWith(CloudHandler.CLOUD_PREFIX_DROPBOX)
                || meta.path.startsWith(CloudHandler.CLOUD_PREFIX_ONE_DRIVE)
                || meta.path.startsWith(CloudHandler.CLOUD_PREFIX_GOOGLE_DRIVE))) {
          // we have cloud accounts, try see if token is expired or not
          CloudUtil.checkToken(meta.path, mainActivity);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP
            && (meta.path.contains(OTGUtil.PREFIX_OTG)
                || meta.path.startsWith(OTGUtil.PREFIX_MEDIA_REMOVABLE))
            && SingletonUsbOtg.getInstance().getUsbOtgRoot() == null) {
          // BS Files: reuse kept access or open the picker at the drive's root
          mainActivity.openUsbDrive();
        } else {
          pendingPath = new PendingPath(meta.path, meta.hideFabInMainFragment);
          closeIfNotLocked();
          if (isLocked()) {
            onDrawerClosed();
          }
        }

        break;
      case MenuMetadata.ITEM_INTENT:
        meta.onClickListener.onClick();
        break;
    }

    return false;
  }

  public void onNavigationItemActionClick(MenuItem item) {
    DrawerViewModel model = new ViewModelProvider(mainActivity).get(DrawerViewModel.class);
    String title = item.getTitle().toString();
    MenuMetadata meta = model.getDrawerMetadata(item);
    String path = meta.path;

    switch (rowKinds.get(item.getItemId(), OTHER_ROW)) {
      case STORAGE_ROW:
        if (!path.equals("/")) {
          GeneralDialogCreation.showPropertiesDialogForStorage(
              RootHelper.generateBaseFile(new File(path), true),
              mainActivity,
              mainActivity.getAppTheme());
        }
        break;
        // not to remove the first bookmark (storage) and permanent bookmarks
      case SERVER_ROW:
      case CLOUD_ROW:
      case BOOKMARK_ROW:
        if (dataUtils.containsBooks(new String[] {title, path}) != -1) {
          mainActivity.renameBookmark(title, path);
        } else if (path.startsWith("smb:/")) {
          mainActivity.showSMBDialog(title, path, true);
        } else if (path.startsWith(SSH_URI_PREFIX)
            || path.startsWith(FTP_URI_PREFIX)
            || path.startsWith(FTPS_URI_PREFIX)) {
          mainActivity.showSftpDialog(title, path, true);
        } else if (path.startsWith(CloudHandler.CLOUD_PREFIX_DROPBOX)) {
          GeneralDialogCreation.showCloudDialog(
              mainActivity, mainActivity.getAppTheme(), OpenMode.DROPBOX);
        } else if (path.startsWith(CloudHandler.CLOUD_PREFIX_GOOGLE_DRIVE)) {
          GeneralDialogCreation.showCloudDialog(
              mainActivity, mainActivity.getAppTheme(), OpenMode.GDRIVE);
        } else if (path.startsWith(CloudHandler.CLOUD_PREFIX_BOX)) {
          GeneralDialogCreation.showCloudDialog(
              mainActivity, mainActivity.getAppTheme(), OpenMode.BOX);
        } else if (path.startsWith(CloudHandler.CLOUD_PREFIX_ONE_DRIVE)) {
          GeneralDialogCreation.showCloudDialog(
              mainActivity, mainActivity.getAppTheme(), OpenMode.ONEDRIVE);
        }
    }
  }

  public int getPhoneStorageCount() {
    return phoneStorageCount;
  }

  /** Drawer items aren't highlighted for the folder being browsed. */
  public void selectCorrectDrawerItemForPath(final String path) {
    deselectEverything();
  }

  /**
   * Select given item id in navigation drawer
   *
   * @param id given item id from menu
   */
  public void selectCorrectDrawerItem(int id) {
    if (id < 0) {
      deselectEverything();
    } else {
      MenuItem item = navView.getMenu().findItem(id);
      navView.setCheckedItem(item);
      actionViewStateManager.selectActionView(item);
    }
  }

  /**
   * Get selected item id
   *
   * @return item id from menu
   */
  public int getDrawerSelectedItem() {
    if (navView.getSelected() == null) {
      return -1;
    }
    return navView.getSelected().getItemId();
  }

  public void setBackgroundColor(@ColorInt int color) {
    mDrawerLayout.setStatusBarBackgroundColor(color);
  }

  public void resetPendingPath() {
    pendingPath = null;
  }

  public void syncState() {
    if (mDrawerToggle != null) {
      mDrawerToggle.syncState();
    }
  }

  public void onConfigurationChanged(Configuration newConfig) {
    if (mDrawerToggle != null) mDrawerToggle.onConfigurationChanged(newConfig);
  }

  public boolean onOptionsItemSelected(MenuItem item) {
    return mDrawerToggle != null && mDrawerToggle.onOptionsItemSelected(item);
  }

  public void setDrawerIndicatorEnabled() {
    if (mDrawerToggle != null) {
      mDrawerToggle.setDrawerIndicatorEnabled(true);
      mDrawerToggle.setHomeAsUpIndicator(R.drawable.ic_drawer_l);
    }
  }

  public void deselectEverything() {
    actionViewStateManager
        .deselectCurrentActionView(); // If you set the item as checked the listener doesn't trigger
    if (navView.getSelected() == null) {
      return;
    }

    navView.deselectItems();

    for (int i = 0; i < navView.getMenu().size(); i++) {
      navView.getMenu().getItem(i).setChecked(false);
    }
  }

  /**
   * @param mode {@link DrawerLayout#LOCK_MODE_LOCKED_CLOSED}, {@link
   *     DrawerLayout#LOCK_MODE_LOCKED_OPEN} or {@link DrawerLayout#LOCK_MODE_UNDEFINED}
   * @throws IllegalArgumentException if you try to {{@link DrawerLayout#LOCK_MODE_LOCKED_OPEN} or
   *     {@link DrawerLayout#LOCK_MODE_UNDEFINED} on a tablet
   */
  private void lock(int mode) {
    if (isOnTablet && mode != DrawerLayout.LOCK_MODE_LOCKED_OPEN) {
      throw new IllegalArgumentException("You can't lock closed or unlock drawer in tablet!");
    }

    mDrawerLayout.setDrawerLockMode(mode, navView);
    isDrawerLocked = true;
  }

  /**
   * Does nothing on tablets {@link #isOnTablet}
   *
   * @param mode {@link DrawerLayout#LOCK_MODE_LOCKED_CLOSED}, {@link
   *     DrawerLayout#LOCK_MODE_LOCKED_OPEN} or {@link DrawerLayout#LOCK_MODE_UNDEFINED}
   */
  public void lockIfNotOnTablet(int mode) {
    if (isOnTablet) {
      return;
    }

    mDrawerLayout.setDrawerLockMode(mode, navView);
    isDrawerLocked = true;
  }

  public void unlockIfNotOnTablet() {
    if (isOnTablet) {
      return;
    }

    mDrawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED, navView);
    isDrawerLocked = false;
  }

  public String getFirstPath() {
    return firstPath;
  }

  public String getSecondPath() {
    return secondPath;
  }

  private SpannableString getSpannableText(String text, String freeSpace, String totalSpace) {

    String s = mainActivity.getString(R.string.free_of, text, freeSpace, totalSpace);

    SpannableString spannableString = new SpannableString(s);

    spannableString.setSpan(new RelativeSizeSpan(0.8f), text.length() + 1, s.length(), 0);

    spannableString.setSpan(
        new TextAppearanceSpan(mainActivity, R.style.DrawerItemDriveSizeTextStyle),
        text.length() + 1,
        s.length(),
        0);

    return spannableString;
  }
}
