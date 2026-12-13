import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * Draws the placeholder jigsaw pictures (original, made of simple shapes) into tools/jigsaw/pictures. Only needed if
 * they are to be drawn again:
 * <pre>  java tools/jigsaw/Placeholders.java</pre>
 */
public class Placeholders {
	private static final int SIDE = 640;

	private interface Drawing {
		void draw(Graphics2D g);
	}

	public static void main(String[] args) throws IOException {
		System.setProperty("java.awt.headless", "true");
		picture("4x4/placeholder_tree", 1, new Color(20, 30, 90), new Color(150, 190, 240), Placeholders::tree);
		picture("4x4/placeholder_snowman", 2, new Color(90, 150, 220), new Color(250, 220, 190), Placeholders::snowman);
		picture("4x4/placeholder_present", 3, new Color(30, 110, 70), new Color(220, 240, 160), Placeholders::present);
		picture("4x4/placeholder_star", 4, new Color(70, 20, 90), new Color(250, 130, 120), Placeholders::star);
		picture("5x5/placeholder_castle", 5, new Color(10, 15, 50), new Color(230, 120, 90), Placeholders::castle);
		picture("5x5/placeholder_village", 6, new Color(15, 50, 80), new Color(170, 140, 210), Placeholders::village);
	}

	/** Sky from corner to corner, rings and snow over it, so that no two tiles are alike; then the subject. */
	private static void picture(String name, int seed, Color from, Color to, Drawing drawing) throws IOException {
		BufferedImage image = new BufferedImage(SIDE, SIDE, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setPaint(new GradientPaint(0, 0, from, SIDE, SIDE, to));
		g.fillRect(0, 0, SIDE, SIDE);
		g.setStroke(new BasicStroke(5));
		g.setColor(new Color(255, 255, 255, 60));
		for (int r = 60; r < 1000; r += 70) {
			circle(g, 500, 120, r, false);
		}
		Random random = new Random(seed);
		for (int i = 0; i < 70; i++) {
			g.setColor(new Color(255, 255, 255, 150 + random.nextInt(105)));
			circle(g, random.nextInt(SIDE), random.nextInt(SIDE), 2 + random.nextInt(7), true);
		}
		drawing.draw(g);
		g.setColor(new Color(120, 20, 30));
		g.setStroke(new BasicStroke(16));
		g.drawRect(8, 8, SIDE - 16, SIDE - 16);
		g.setColor(new Color(240, 200, 80));
		g.setStroke(new BasicStroke(4));
		g.drawRect(18, 18, SIDE - 36, SIDE - 36);
		g.dispose();
		Path file = Path.of("tools/jigsaw/pictures", name + ".png");
		Files.createDirectories(file.getParent());
		ImageIO.write(image, "png", file.toFile());
	}

	private static void circle(Graphics2D g, int x, int y, int r, boolean filled) {
		Ellipse2D circle = new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r);
		if (filled) {
			g.fill(circle);
		} else {
			g.draw(circle);
		}
	}

	private static void shape(Graphics2D g, Color colour, int... xy) {
		Polygon shape = new Polygon();
		for (int i = 0; i < xy.length; i += 2) {
			shape.addPoint(xy[i], xy[i + 1]);
		}
		g.setColor(colour);
		g.fill(shape);
		g.setColor(colour.darker().darker());
		g.setStroke(new BasicStroke(4));
		g.draw(shape);
	}

	private static void box(Graphics2D g, Color colour, int x, int y, int width, int height) {
		shape(g, colour, x, y, x + width, y, x + width, y + height, x, y + height);
	}

	private static void ball(Graphics2D g, Color colour, int x, int y, int r) {
		g.setColor(colour);
		circle(g, x, y, r, true);
		g.setColor(new Color(255, 255, 255, 170));
		circle(g, x - r / 3, y - r / 3, r / 4, true);
		g.setColor(colour.darker().darker());
		g.setStroke(new BasicStroke(3));
		circle(g, x, y, r, false);
	}

	private static void hills(Graphics2D g, int left, int right) {
		Path2D hill = new Path2D.Double();
		hill.moveTo(0, left);
		hill.curveTo(200, left - 90, 420, right + 70, SIDE, right);
		hill.lineTo(SIDE, SIDE);
		hill.lineTo(0, SIDE);
		hill.closePath();
		g.setPaint(new GradientPaint(0, left, Color.WHITE, SIDE, SIDE, new Color(150, 180, 220)));
		g.fill(hill);
	}

	private static void star(Graphics2D g, Color colour, int x, int y, int r, int points) {
		int[] xy = new int[points * 4];
		for (int i = 0; i < points * 2; i++) {
			double angle = Math.PI * i / points - Math.PI / 2;
			double reach = i % 2 == 0 ? r : r * 0.45;
			xy[2 * i] = (int) Math.round(x + Math.cos(angle) * reach);
			xy[2 * i + 1] = (int) Math.round(y + Math.sin(angle) * reach);
		}
		shape(g, colour, xy);
	}

	private static void tree(Graphics2D g) {
		hills(g, 520, 560);
		box(g, new Color(110, 70, 40), 275, 520, 70, 80);
		Color[] greens = {new Color(20, 90, 50), new Color(30, 120, 60), new Color(50, 150, 80)};
		for (int i = 0; i < 3; i++) {
			int top = 330 - i * 130;
			int half = 240 - i * 65;
			shape(g, greens[i], 310, top - 40, 310 + half, top + 210, 310 - half, top + 210);
		}
		Color[] balls = {Color.RED, Color.ORANGE, Color.MAGENTA, Color.CYAN, Color.YELLOW};
		int[][] at = {{310, 170}, {250, 250}, {370, 265}, {210, 370}, {310, 345}, {400, 395}, {140, 510}, {240, 480}, {345, 500},
				{450, 480}, {300, 415}, {510, 525}};
		for (int i = 0; i < at.length; i++) {
			ball(g, balls[i % 5], at[i][0], at[i][1], 14 + i % 3 * 5);
		}
		star(g, Color.YELLOW, 310, 55, 45, 5);
		box(g, new Color(200, 40, 60), 70, 545, 80, 60);
		box(g, new Color(60, 80, 200), 500, 560, 60, 50);
	}

	private static void snowman(Graphics2D g) {
		hills(g, 480, 430);
		ball(g, new Color(250, 250, 255), 330, 470, 140);
		ball(g, new Color(245, 248, 255), 330, 285, 100);
		ball(g, new Color(250, 250, 255), 330, 150, 70);
		box(g, new Color(40, 40, 50), 265, 40, 130, 60);
		box(g, new Color(40, 40, 50), 235, 95, 190, 18);
		shape(g, Color.ORANGE, 330, 150, 440, 170, 330, 172);
		g.setColor(Color.BLACK);
		circle(g, 305, 132, 9, true);
		circle(g, 355, 132, 9, true);
		for (int i = 0; i < 4; i++) {
			ball(g, new Color(30 + i * 50, 30, 60), 330, 250 + i * 75, 13);
		}
		shape(g, new Color(200, 30, 40), 262, 200, 398, 200, 405, 235, 255, 235);
		shape(g, new Color(230, 60, 60), 262, 225, 300, 235, 270, 380, 230, 365);
		g.setColor(new Color(90, 60, 30));
		g.setStroke(new BasicStroke(12));
		g.drawLine(240, 270, 90, 190);
		g.drawLine(120, 205, 105, 150);
		g.drawLine(420, 270, 560, 330);
		g.drawLine(530, 318, 580, 280);
		shape(g, new Color(30, 110, 60), 560, 340, 620, 520, 500, 520);
		shape(g, new Color(30, 90, 60), 80, 380, 140, 540, 25, 540);
		star(g, Color.YELLOW, 110, 80, 40, 8);
	}

	private static void present(Graphics2D g) {
		hills(g, 560, 500);
		box(g, new Color(200, 40, 50), 110, 280, 420, 290);
		for (int i = 0; i < 7; i++) {
			shape(g, new Color(170, 20, 40 + i * 20), 110 + i * 60, 280, 140 + i * 60, 280, 110 + i * 60, 400);
			ball(g, new Color(240, 140 + i * 15, 60), 145 + i * 58, 430 + i % 3 * 50, 14);
		}
		box(g, new Color(220, 60, 60), 85, 210, 470, 80);
		box(g, new Color(250, 210, 80), 280, 210, 80, 360);
		shape(g, new Color(250, 190, 60), 320, 205, 180, 70, 120, 130, 170, 200);
		shape(g, new Color(255, 220, 100), 320, 205, 440, 50, 530, 110, 470, 200);
		ball(g, new Color(250, 160, 40), 320, 195, 35);
		box(g, new Color(60, 90, 200), 490, 500, 110, 100);
		box(g, Color.WHITE, 535, 500, 20, 100);
		ball(g, Color.CYAN, 70, 580, 38);
		star(g, Color.WHITE, 70, 70, 38, 6);
		shape(g, new Color(250, 250, 230), 560, 235, 620, 260, 600, 330, 540, 300);
	}

	private static void star(Graphics2D g) {
		Color[] colours = {new Color(250, 220, 80), new Color(240, 120, 40), new Color(250, 240, 180), new Color(200, 40, 70)};
		star(g, colours[1], 320, 320, 300, 8);
		star(g, colours[0], 320, 320, 235, 5);
		star(g, colours[3], 320, 320, 130, 6);
		star(g, colours[2], 320, 320, 65, 12);
		Color[] rainbow = {Color.RED, Color.ORANGE, Color.YELLOW, Color.GREEN, Color.CYAN, Color.BLUE, Color.MAGENTA, Color.PINK};
		for (int i = 0; i < 8; i++) {
			double angle = Math.PI * (i + 0.5) / 4;
			ball(g, rainbow[i], (int) (320 + 225 * Math.cos(angle)), (int) (320 + 225 * Math.sin(angle)), 22 + i * 3);
		}
		box(g, Color.CYAN, 40, 40, 50, 50);
		ball(g, Color.GREEN, 580, 65, 30);
		shape(g, Color.PINK, 65, 540, 110, 610, 30, 610);
		star(g, Color.WHITE, 580, 580, 35, 4);
	}

	private static void castle(Graphics2D g) {
		ball(g, new Color(250, 245, 210), 520, 110, 60);
		hills(g, 520, 500);
		box(g, new Color(120, 120, 140), 170, 260, 300, 290);
		int[][] towers = {{90, 200, 110, 360}, {430, 170, 120, 390}, {270, 130, 100, 200}};
		Color[] stones = {new Color(105, 105, 130), new Color(135, 130, 150), new Color(150, 140, 160)};
		Color[] roofs = {new Color(170, 40, 60), new Color(50, 80, 160), new Color(130, 50, 140)};
		for (int i = 0; i < 3; i++) {
			int[] t = towers[i];
			box(g, stones[i], t[0], t[1], t[2], t[3]);
			shape(g, roofs[i], t[0] - 20, t[1], t[0] + t[2] / 2, t[1] - 110, t[0] + t[2] + 20, t[1]);
			for (int w = 0; w < t[3] / 110; w++) {
				box(g, new Color(250, 200 - w * 25, 80), t[0] + t[2] / 2 - 12, t[1] + 35 + w * 90, 24, 42);
			}
		}
		g.setColor(new Color(70, 70, 90));
		for (int i = 0; i < 24; i++) {
			g.fillRect(185 + i * 47 % 230, 345 + i * 31 % 180, 26, 9);
		}
		box(g, new Color(60, 40, 30), 270, 430, 100, 120);
		g.setColor(new Color(60, 40, 30));
		circle(g, 320, 430, 50, true);
		g.setColor(new Color(160, 130, 60));
		for (int i = 0; i < 4; i++) {
			g.fillRect(283 + i * 24, 390, 6, 160);
		}
		shape(g, new Color(200, 190, 180), 270, 552, 370, 552, 480, 620, 180, 620);
		shape(g, new Color(20, 80, 50), 50, 440, 95, 580, 15, 580);
		shape(g, new Color(30, 100, 60), 590, 420, 625, 590, 550, 590);
		star(g, Color.YELLOW, 90, 70, 26, 5);
		star(g, Color.WHITE, 210, 60, 20, 4);
		shape(g, Color.RED, 140, 92, 190, 105, 140, 122);
	}

	private static void village(Graphics2D g) {
		hills(g, 330, 380);
		Color[] walls = {new Color(190, 90, 70), new Color(200, 170, 110), new Color(110, 140, 170), new Color(160, 110, 150)};
		int[][] houses = {{45, 250, 130}, {230, 210, 150}, {450, 280, 140}, {130, 420, 160}, {370, 440, 150}};
		for (int i = 0; i < houses.length; i++) {
			int x = houses[i][0];
			int y = houses[i][1];
			int w = houses[i][2];
			box(g, walls[i % 4], x, y, w, w * 3 / 4);
			shape(g, new Color(250, 250, 255 - i * 15), x - 18, y, x + w / 2, y - w / 2, x + w + 18, y);
			box(g, new Color(250, 220, 100 + i * 20), x + 18, y + 22, 34, 34);
			box(g, new Color(90, 60, 40), x + w - 52, y + w * 3 / 4 - 62, 34, 62);
			box(g, new Color(120, 50, 40), x + w - 40, y - w / 2 + 4, 18, 46);
		}
		ball(g, new Color(250, 250, 220), 90, 90, 45);
		for (int i = 0; i < 6; i++) {
			int x = 30 + i * 112;
			shape(g, new Color(20, 80 + i * 18, 50), x, 540 - i % 2 * 30, x + 38, 625, x - 38, 625);
		}
		shape(g, new Color(120, 180, 230), 280, 390, 350, 380, 380, 410, 300, 420);
		star(g, Color.YELLOW, 330, 60, 30, 5);
		star(g, Color.WHITE, 570, 70, 24, 6);
	}
}
