/*
 * Copyright (C) 2014-2026 Arpit Khurana <arpitkh96@gmail.com>, Vishal Nehra <vishalmeham2@gmail.com>,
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
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.content.res.AppCompatResources;

/**
 * BS Files: icon of a side menu section title, a white glyph on a blue circle. The menu tints every
 * row icon with the text color and sizes it to 24dp, so this keeps its own colors by ignoring tints
 * and color filters, and keeps its own size.
 */
final class SectionIconDrawable extends Drawable {

  private static final int CIRCLE_COLOR = 0xFF0582F4;

  /** Glyph size as a share of the circle: 17dp on the 28dp circle. */
  private static final float GLYPH_SCALE = 17f / 28f;

  private final Paint circlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Drawable glyph;
  private final int size;

  /**
   * @param size circle diameter in pixels
   */
  SectionIconDrawable(@NonNull Context context, @DrawableRes int glyphRes, int size) {
    circlePaint.setColor(CIRCLE_COLOR);
    glyph = AppCompatResources.getDrawable(context, glyphRes).mutate();
    this.size = size;
  }

  @Override
  public void setBounds(int left, int top, int right, int bottom) {
    super.setBounds(left, top, left + size, top + size);
  }

  @Override
  protected void onBoundsChange(@NonNull Rect bounds) {
    int glyphSize = Math.round(size * GLYPH_SCALE);
    int left = bounds.centerX() - glyphSize / 2;
    int top = bounds.centerY() - glyphSize / 2;
    glyph.setBounds(left, top, left + glyphSize, top + glyphSize);
  }

  @Override
  public void draw(@NonNull Canvas canvas) {
    Rect bounds = getBounds();
    canvas.drawCircle(bounds.exactCenterX(), bounds.exactCenterY(), size / 2f, circlePaint);
    glyph.draw(canvas);
  }

  @Override
  public int getIntrinsicWidth() {
    return size;
  }

  @Override
  public int getIntrinsicHeight() {
    return size;
  }

  @Override
  public void setTintList(@Nullable ColorStateList tint) {}

  @Override
  public void setColorFilter(@Nullable ColorFilter colorFilter) {}

  @Override
  public void setAlpha(int alpha) {}

  @Override
  public int getOpacity() {
    return PixelFormat.TRANSLUCENT;
  }
}
