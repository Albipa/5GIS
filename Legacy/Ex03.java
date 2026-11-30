package se.kth.ag2411.mapalgebra;

import java.awt.image.BufferedImage;

import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JScrollPane;


// Operations

//	localSum - input1.asc input2.asc output.asc scale
//		cell-by-cell sum of two layers

//	focalVariety - input.asc output.asc radius isSquare scale
//		number of distinct values in each cell's neighborhood

//	zonalMinimum value.asc zone.asc output.asc scale
//		minimum value of the value layer within each zone

public class Ex03 {

    public static void main(String[] args) {

        if (args.length == 0) {
            System.out.println("No arguments!");
            return;
        }

        String operation = args[0];

        Layer layer1;
        Layer layer2 = null; //default
        Layer outLayer;

        String outputFile;
        int scale;

        
        if (operation.equals("localSum")) {

            if (args.length != 5) {
                System.out.println("Exactly 5 arguments needed for localSum");
                System.out.println("The arguments are: localSum input1.asc input2.asc output.asc scale");
                return;
            }

            layer1 = new Layer("Layer 1", args[1]);
            layer2 = new Layer("Layer 2", args[2]);

            outputFile = args[3];
            scale = Integer.parseInt(args[4]);

         // Check scale
            if (scale <= 0) {
                System.out.println("Scale must be > 0 !");
                return;
            }        
            
            outLayer = layer1.localSum(layer2, "Local Sum");

            
        } else if (operation.equals("focalVariety")) {

            if (args.length != 6) {
                System.out.println("Exactly 6 arguments needed for focalvariety");
                System.out.println("The arguments are: focalVariety input.asc output.asc radius isSquare(True/False) scale");
                return;
            }

            layer1 = new Layer("Layer 1", args[1]);

            outputFile = args[2];

            int r = Integer.parseInt(args[3]);
            boolean isSquare = Boolean.parseBoolean(args[4]);
            scale = Integer.parseInt(args[5]);

         // Check radius and scale
            if (r < 0) {
                System.out.println("Please enter positive radius");
                return;
            }

            if (scale <= 0) {
                System.out.println("Scale must be > 0 !");
                return;
            }

            outLayer = layer1.focalVariety(r, isSquare, "Focal Variety");

            
            
        } else if (operation.equals("zonalMinimum")) {

            if (args.length != 5) {
                System.out.println("Exactly 5 arguments needed for zonalMinimum");
                System.out.println("The arguments are: zonalMinimum value.asc zone.asc output.asc scale");
                return;
            }

            layer1 = new Layer("Value Layer", args[1]);
            layer2 = new Layer("Zone Layer", args[2]);

            outputFile = args[3];
            scale = Integer.parseInt(args[4]);

            // Check scale
            if (scale <= 0) {
                System.out.println("Scale must be > 0 !");
                return;
            }   
            
            outLayer = layer1.zonalMinimum(layer2, "Zonal Minimum");

        } else {

        	// no method could be called
            System.out.println("No method could be called. Unknown operation: " + operation);
            return;
        }

        
// Checking if everything worked!
        if (outLayer == null) {
            System.out.println("Operation could not be completed.");
            return;
        }

        
        // Print input and output layers
        layer1.print();

        if (layer2 != null) {
            layer2.print();
        }

        outLayer.print();

        // Save output layer
        outLayer.save(outputFile);

        // Display the layers
        JFrame frame = new JFrame("Map Algebra - " + operation);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        JPanel panel = new JPanel();

        Layer[] layers;

        if (layer2 == null) {
            layers = new Layer[]{layer1, outLayer};
        } else {
            layers = new Layer[]{layer1, layer2, outLayer};
        }

        for (Layer layer : layers) {

            BufferedImage image = layer.toImage();

            MapPanel mapPanel = new MapPanel(image, scale);

            mapPanel.setPreferredSize(
                new java.awt.Dimension(
                    image.getWidth() * scale,
                    image.getHeight() * scale
                )
            );

            panel.add(mapPanel);
        }

        frame.add(new JScrollPane(panel));
        frame.pack();
        frame.setVisible(true);
    }
}