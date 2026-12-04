package se.kth.ag2411.mapalgebra;

import javax.swing.JPanel;

import java.awt.Graphics;
import java.awt.image.BufferedImage;

public class MapPanel extends JPanel {
	/**
	 * 
	 */
	private static final long serialVersionUID = 1L;
	public BufferedImage image;
	public int scale;
	
	public MapPanel(BufferedImage image, int scale) {
		super();
		this.image = image;
		this.scale = scale;
	}
	
	@Override
	protected void paintComponent(Graphics g) {
		super.paintComponent(g);
		drawMap(g);
	}

	// MODIFIED (generator project): Let specialized raster views reuse this panel's paint lifecycle.
	protected void drawMap(Graphics g) {
		g.drawImage(image,  0,  0,  image.getWidth()*scale, image.getHeight()*scale, this);
	}
	
}
