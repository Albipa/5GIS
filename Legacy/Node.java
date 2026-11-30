package se.kth.ag2411.network;

import java.util.LinkedList;


public class Node {
	
	public String name;
	public double value;
	public LinkedList<Arc> outArcs;
	
	public Node(String name) {
		
		this.name = name;
		this.value = Double.POSITIVE_INFINITY;
		this.outArcs = new LinkedList<Arc>();
		
		}

}
