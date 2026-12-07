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

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ViewConfiguration;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;

/**
 * A {@link DrawerLayout} whose open drawer only closes on a clearly horizontal swipe, so scrolling
 * the drawer doesn't drag it off screen.
 */
public class StickyDrawerLayout extends DrawerLayout {
  /** How many times the normal touch slop a swipe must travel before it may close the drawer. */
  private static final int CLOSE_SLOP_MULTIPLIER = 4;

  /** How many times larger the horizontal movement must be than the vertical one. */
  private static final float HORIZONTAL_DOMINANCE = 2f;

  private final int closeSlop;
  private float downX;
  private float downY;
  private boolean swipeCanClose;

  public StickyDrawerLayout(@NonNull Context context) {
    this(context, null);
  }

  public StickyDrawerLayout(@NonNull Context context, @Nullable AttributeSet attrs) {
    this(context, attrs, 0);
  }

  public StickyDrawerLayout(
      @NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
    super(context, attrs, defStyleAttr);
    closeSlop = ViewConfiguration.get(context).getScaledTouchSlop() * CLOSE_SLOP_MULTIPLIER;
  }

  @Override
  public boolean onInterceptTouchEvent(MotionEvent ev) {
    if (!isDrawerOpen(GravityCompat.START)) {
      return super.onInterceptTouchEvent(ev);
    }

    switch (ev.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        downX = ev.getX();
        downY = ev.getY();
        swipeCanClose = false;
        break;
      case MotionEvent.ACTION_MOVE:
        if (!swipeCanClose) {
          float dx = Math.abs(ev.getX() - downX);
          float dy = Math.abs(ev.getY() - downY);
          if (dx < closeSlop || dx < dy * HORIZONTAL_DOMINANCE) {
            return false;
          }
          swipeCanClose = true;
        }
        break;
      default:
        break;
    }
    return super.onInterceptTouchEvent(ev);
  }
}
