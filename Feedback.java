import java.util.*;
public class Feedback {
 private final DataTable training;private final double[] range=new double[DataTable.FEATURES.length];
 public Feedback(DataTable training){this.training=training;for(int j=0;j<range.length;j++){final int k=j;var s=training.rows.stream().mapToDouble(r->r.x()[k]).summaryStatistics();range[j]=Math.max(1e-9,s.getMax()-s.getMin());}}
 public static double creditLimit(double[] x){double capacity=Math.max(0,x[0]/12*(1-Math.min(1,x[3]+x[4])));double factor=Math.max(0,Math.min(1,(x[1]-300)/550));return Math.min(50000,Math.floor(Math.max(0,capacity*3*factor+0.05*x[5]) /100)*100);}
 public DataTable.Record nearest(double[] x,boolean higher){DataTable.Record best=null;double distance=Double.POSITIVE_INFINITY;for(var r:training.rows){if(r.label()!=1||(higher&&creditLimit(r.x())<=creditLimit(x)))continue;double d=0;for(int j=0;j<x.length;j++)d+=Math.pow((x[j]-r.x()[j])/range[j],2);if(d<distance){distance=d;best=r;}}return best;}
 public String recommendations(double[] x,boolean approved){var r=nearest(x,approved);if(r==null)return "No eligible comparison record found.";StringBuilder s=new StringBuilder();for(int j=0;j<x.length;j++){boolean increase=j==0||j==1||j==5||j==6;if(increase?r.x()[j]>x[j]:r.x()[j]<x[j])s.append(String.format(Locale.US,"%s %s toward %.3f (current %.3f)%n",increase?"Increase":"Reduce",DataTable.FEATURES[j].replace('_',' '),r.x()[j],x[j]));}return s.length()==0?"No favorable differences found in the closest comparison.":s.toString();}
}
