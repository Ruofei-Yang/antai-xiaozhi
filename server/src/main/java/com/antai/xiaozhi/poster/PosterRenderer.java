package com.antai.xiaozhi.poster;

import com.antai.xiaozhi.controller.dto.ListingVO;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.List;

/**
 * 房源清单海报：一张图里用「条目」罗列多套房源。
 *
 * 上游：PosterRenderController.render；
 * 下游：直接输出 PNG byte[]，不依赖浏览器/前端画布。
 *
 * 设计原则：只讲三件事——位置、面积、价格；面积和价格右对齐，方便纵向比价。
 * 配色与小程序保持一致：深海军蓝页头 + 科技蓝价格 + 白色底，不用渐变/阴影。
 * 高度随条数变化：12 条以内都在一屏内，不切图。
 */
@Component
public class PosterRenderer {

    private static final int W = 900;
    private static final int HEADER = 170;
    private static final int ROW = 168;
    private static final int FOOTER = 130;

    private static final Color BG = new Color(0xF7, 0xF9, 0xFD);
    private static final Color INK = new Color(0x0E, 0x1F, 0x3A);
    private static final Color MUTED = new Color(0x5A, 0x6B, 0x84);
    private static final Color LIGHT = new Color(0x8A, 0x99, 0xAD);
    private static final Color BLUE = new Color(0x25, 0x63, 0xEB);
    private static final Color BLUE_DEEP = new Color(0x1D, 0x4E, 0xD8);
    private static final Color HEADER_BG = new Color(0x0A, 0x1F, 0x3D);
    private static final Color LINE = new Color(0xE5, 0xEB, 0xF4);

    /** 输出结果：PNG 字节 + 宽高，Controller 直接 base64。 */
    public record Rendered(byte[] png, int width, int height) {
    }

    /** 画整张图：页头 + N 行房源 + 页脚，高度随条数增长。 */
    public Rendered renderList(List<ListingVO> listings) {
        int n = Math.max(1, listings.size());
        int h = HEADER + ROW * n + FOOTER;
        BufferedImage img = new BufferedImage(W, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        g.setColor(BG);
        g.fillRect(0, 0, W, h);
        drawHeader(g, listings.size());

        int y = HEADER;
        for (int i = 0; i < listings.size(); i++) {
            drawRow(g, listings.get(i), i + 1, y);
            y += ROW;
        }
        drawFooter(g, h);

        g.dispose();
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(img, "png", out);
            return new Rendered(out.toByteArray(), W, h);
        } catch (Exception e) {
            throw new IllegalStateException("海报渲染失败", e);
        }
    }

    /** 页头：深海军蓝实色 + 底部蓝线，右侧显示总条数。 */
    private void drawHeader(Graphics2D g, int count) {
        // 实色页头，不用渐变；底部一条蓝线做品牌识别。
        g.setColor(HEADER_BG);
        g.fillRect(0, 0, W, HEADER);
        g.setColor(BLUE);
        g.fillRect(0, HEADER - 5, W, 5);

        g.setColor(Color.WHITE);
        g.setFont(font(Font.BOLD, 42));
        g.drawString("安泰房产", 60, 100);
        g.setFont(font(Font.PLAIN, 28));
        g.setColor(new Color(0xA9, 0xC4, 0xF7));
        drawRight(g, "精选房源 " + count + " 套", W - 60, 100);
    }

    /** 单行：序号、小区/位置、面积、价格，价格整组右对齐。 */
    private void drawRow(Graphics2D g, ListingVO v, int index, int top) {
        // 序号
        g.setColor(BLUE);
        g.setFont(font(Font.BOLD, 40));
        g.drawString(String.format("%02d", index), 60, top + 66);

        // 小区 + 位置
        g.setColor(INK);
        g.setFont(font(Font.BOLD, 38));
        g.drawString(clip(g, nz(v.communityName(), "未命名"), 300), 130, top + 62);

        StringBuilder meta = new StringBuilder();
        if (v.building() != null) meta.append(v.building());
        if (v.unit() != null) meta.append(v.unit());
        if (v.roomNo() != null) meta.append(v.roomNo());
        if (v.rooms() != null) {
            meta.append("  ").append(v.rooms()).append("室")
                    .append(v.halls() == null ? "0" : v.halls()).append("厅");
        }
        if (v.floor() != null) {
            meta.append("  ").append(v.floor()).append("/")
                    .append(v.floorTotal() == null ? "?" : v.floorTotal()).append("层");
        }
        g.setColor(MUTED);
        g.setFont(font(Font.PLAIN, 24));
        g.drawString(clip(g, meta.toString().trim(), 430), 130, top + 106);

        // 面积（右列）
        boolean rent = v.dealType() != null && v.dealType().contains("租");
        g.setColor(LIGHT);
        g.setFont(font(Font.PLAIN, 20));
        g.drawString("面积", 570, top + 56);
        g.setColor(INK);
        g.setFont(font(Font.BOLD, 42));
        String area = v.area() == null ? "—" : trimZero(v.area().toPlainString());
        g.drawString(area + " ㎡", 570, top + 104);

        // 价格（最右列，科技蓝）：数字+单位作为一组整体右对齐到 W-60，
        // 否则 4 位数的“1000 万”会把单位顶出画布。
        String price = rent
                ? (v.rentPrice() == null ? "—" : trimZero(v.rentPrice().toPlainString()))
                : (v.salePrice() == null ? "—" : trimZero(v.salePrice().toPlainString()));
        String unit = rent ? "元" : "万";
        int priceSize = 52;
        g.setFont(font(Font.BOLD, priceSize));
        int pw = g.getFontMetrics().stringWidth(price);
        g.setFont(font(Font.PLAIN, 26));
        int uw = g.getFontMetrics().stringWidth(unit);
        int start = W - 60 - pw - 8 - uw;
        if (start < 620) {
            priceSize = 42;
            g.setFont(font(Font.BOLD, priceSize));
            pw = g.getFontMetrics().stringWidth(price);
            start = W - 60 - pw - 8 - uw;
        }
        g.setColor(LIGHT);
        g.setFont(font(Font.PLAIN, 20));
        drawRight(g, rent ? "月租" : "总价", W - 60, top + 56);
        g.setColor(BLUE_DEEP);
        g.setFont(font(Font.BOLD, priceSize));
        g.drawString(price, start, top + 106);
        g.setFont(font(Font.PLAIN, 26));
        g.drawString(unit, start + pw + 8, top + 106);

        g.setColor(LINE);
        g.fillRect(60, top + ROW - 14, W - 120, 2);
    }

    /** 页脚：免责声明 + 右侧短蓝线。 */
    private void drawFooter(Graphics2D g, int h) {
        g.setColor(LIGHT);
        g.setFont(font(Font.PLAIN, 24));
        g.drawString("安泰小智 · 房源信息以实际看房为准", 60, h - 50);
        g.setColor(BLUE);
        g.fillRect(W - 160, h - 52, 100, 4);
    }

    /** 按像素宽度截断并加省略号，避免文字压到下一列。 */
    private String clip(Graphics2D g, String text, int maxWidth) {
        if (g.getFontMetrics().stringWidth(text) <= maxWidth) return text;
        String s = text;
        while (s.length() > 1 && g.getFontMetrics().stringWidth(s + "…") > maxWidth) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "…";
    }

    /** 统一字体；服务器没装微软雅黑时 Java 会回退到系统无衬线字体。 */
    private Font font(int style, int size) {
        return new Font("Microsoft YaHei", style, size);
    }

    /** 以 right 为右边界画文字。 */
    private void drawRight(Graphics2D g, String text, int right, int baseline) {
        int w = g.getFontMetrics().stringWidth(text);
        g.drawString(text, right - w, baseline);
    }

    /** 空值兜底：没填的字段用占位符，避免画布上出现 null。 */
    private String nz(String s, String fallback) {
        return (s == null || s.isBlank()) ? fallback : s;
    }

    /** 去掉 2.00 这种多余小数，让价格更紧凑。 */
    private String trimZero(String s) {
        if (s.contains(".")) {
            s = s.replaceAll("0+$", "");
            if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        }
        return s;
    }
}