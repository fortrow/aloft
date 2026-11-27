package io.extendedweb.aloft.bridge;

/**
 * Platform-agnostic computed CSS box-model, layout, typography, shadow, and interaction properties
 * resolved from CSS-framework classes + inline styles.
 */
public final class AloftComputedStyle {

    public String backgroundColor = null;
    public String backgroundGradientEnd = null;
    public String textColor = null;
    public String borderColor = null;
    public int borderWidthDp = 0;
    public int cornerRadiusDp = 0;
    public boolean softSurface = false;
    public String softColor = null;

    public int paddingTopDp = 0;
    public int paddingRightDp = 0;
    public int paddingBottomDp = 0;
    public int paddingLeftDp = 0;

    public int marginTopDp = 0;
    public int marginRightDp = 0;
    public int marginBottomDp = 0;
    public int marginLeftDp = 0;

    public int fontSizeSp = 15;
    public boolean fontBold = false;
    public boolean fontSemiBold = false;
    public boolean fontMono = false;
    public float lineHeightMultiplier = 1.45f;
    public String textAlign = "left"; // left | center | right
    public float opacity = 1.0f;

    public boolean visible = true;
    public boolean textSelectable = true;
    public boolean fullWidth = false;
    public boolean centerHorizontal = false;
    public boolean minHeightScreen = false;
    public int maxWidthDp = -1;

    public String flexDirection = "column"; // row | column
    public boolean flexWrap = false;
    public int gapDp = 0;
    public String justifyContent = "start"; // start | center | end | between
    public String alignItems = "stretch";   // start | center | end | stretch
    public int gridColumns = 1;
    public int elevationDp = 0;

    public void setPaddingAll(int dp) {
        paddingTopDp = paddingRightDp = paddingBottomDp = paddingLeftDp = dp;
    }

    public void setPaddingXY(int xDp, int yDp) {
        paddingLeftDp = paddingRightDp = xDp;
        paddingTopDp = paddingBottomDp = yDp;
    }
}
