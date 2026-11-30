package se.kth.ag2411.network;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.HashMap;

public class Network {
	
	// Attributes 
	 public String name; 
	 public HashMap<String, Node> nodeMap; 
	  
	 // Constructor 
	 public Network(String name, String inputFileName) { 
	   
		 // Initialize the attributes 
		 this.name = name; 
		 this.nodeMap = new HashMap<String, Node>(); 
	 
		 // You MAY need these local variables to store values or objects   
		 // temporarily while constructing a new Network object 
		 String line, arcID, tailName, headName; 
		 Node tail, head; 
		 double length; 
		 Arc forwardArc, backwardArc; 
	 
		 try { 
			 // Get access to the contents of an ASCII file 
			 File file = new File(inputFileName); 
			 FileReader fReader = new FileReader(file); 
			 BufferedReader bReader = new BufferedReader(fReader); 
	 
			 // Skip the header 
			 line = bReader.readLine(); 
	 
			 // Read the second line, which represents the first  
			 // (undirected) arc stored in the file 
			 line = bReader.readLine(); 
	 
			 // Store each element of the network in forward star form. 
			 while (line != null) {   
				 // Split each line into an array of 4 Strings 
				 // using , as separator. 
				 String[] tokens = line.split(","); 
				 arcID = tokens[0]; 
				 tailName = tokens[1]; 
				 headName = tokens[2]; 
				 length = Double.parseDouble(tokens[3]);   
	  
				 if(nodeMap.containsKey(tailName)) {
					 tail = nodeMap.get(tailName);
				 }else {
					 tail = new Node(tailName);
					 nodeMap.put(tailName, tail);
				 }
				 
				 if(nodeMap.containsKey(headName)) {
					 head = nodeMap.get(headName);
				 }else {
					 head = new  Node(headName);
					 nodeMap.put(headName, head);
				 }
				 
				 
				 forwardArc = new Arc(arcID+'a', tail, head, length);
				 backwardArc = new Arc(arcID+'b', head, tail, length);
				 
				 tail.outArcs.add(forwardArc);
				 head.outArcs.add(backwardArc);
				 
				 // Do the following. 
				 // Check if nodeMap contains a Node whose name is 
				 // tailName or headName. 
				 // If not, create it, assign it to tail or head, and add 
				 // it to nodeMap. 
				 // Otherwise, retrieve it from nodeMap. 
				 // Then, create two Arcs: 
				 // one from tail to head, to be added to outArcs of tail 
				 // one from head to tail, to be added to outArcs of head 
	     
				 // Read the next line 
				 line = bReader.readLine();   } 
			 bReader.close();
		 } catch (Exception e) { 
			 e.printStackTrace(); 
		 } 
	} 

	 // Other methods 
	 public void save(String outputFileName) { 
		
		 try {
				File file = new File(outputFileName);
				FileWriter fWriter = new FileWriter(file);
				fWriter.write("TLID,NAME,LENGTH"+"\n");
				// Node node;
				for (String nodeName: nodeMap.keySet()) { // loop thru nodeMap 
					 for (Arc a : nodeMap.get(nodeName).outArcs) {
						 String TLID = a.name.substring(0, a.name.length()-1);
						 fWriter.write(TLID + "," + a.name + "," + a.length +"\n");
					 }
				 }
				fWriter.close();

			} catch (Exception e) {
				e.printStackTrace();
			}

		 // Do something 
	 } 
	 
	 public void printNodes(){ 
	   
		 System.out.println("\tNODE NAME\tVALUE"); 
		 Node node; 
		 for (String nodeName: nodeMap.keySet()) { // loop thru nodeMap 
			 node = nodeMap.get(nodeName); 
			 System.out.print("\t" + node.name); // \t represents tab space 
			 System.out.print("\t\t" + node.value); 
			 System.out.println(); 
		 } 
	 } 
	  
	 public void printArcs(){ 
		 
		 System.out.println("\tARC NAME\tTAIL\tHEAD\tLENGTH");
		 // Arc arc;
		 for (String nodeName: nodeMap.keySet()) { // loop thru nodeMap 
			 for (Arc a : nodeMap.get(nodeName).outArcs) {
				 System.out.println("\t"+ a.name + "\t" + "\t"+ a.tail.name +"\t"+ a.head.name + "\t"+ a.length );
			 }
		 }
	 
		 // Do something 
	 } 

}
