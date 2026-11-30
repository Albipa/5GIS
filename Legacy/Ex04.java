package se.kth.ag2411.network;

public class Ex04 {
	public static void main(String[] args ) {
		
		if (args.length == 0) {
			System.out.println("No args!");
			return;
		} else if (args.length != 2) {
			System.out.println("Too many / Too few args!");
			return;
		}
	String input = args[0];
	String output = args[1];
	
	Network network = new Network("Maryland", input);
	
	network.printNodes();
	network.printArcs();
	network.save(output);
	
	
	}
}
