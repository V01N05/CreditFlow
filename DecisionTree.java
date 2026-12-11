import java.util.*;
public class DecisionTree {
 public record Node(int feature,double threshold,int classification,Node left,Node right){int predict(double[] x){return feature<0?classification:(x[feature]<=threshold?left:right).predict(x);}}
 public record Decision(int feature,double threshold,double gain){}
 private final Random random; private final int maxDepth,minLeaf; private Node root;
 public DecisionTree(Random random,int maxDepth,int minLeaf){this.random=random;this.maxDepth=maxDepth;this.minLeaf=minLeaf;}
 public static double gini(int positives,int n){if(n==0)return 0;double p=(double)positives/n;return 2*p*(1-p);}
 public Decision decisionMaker(List<DataTable.Record> rows){int n=rows.size(),p=rows.stream().mapToInt(DataTable.Record::label).sum();double base=gini(p,n);Decision best=new Decision(-1,0,0);List<Integer> features=new ArrayList<>();for(int j=0;j<DataTable.FEATURES.length;j++)features.add(j);Collections.shuffle(features,random);
 for(int f:features.subList(0,(int)Math.sqrt(features.size()))){List<DataTable.Record> sorted=new ArrayList<>(rows);sorted.sort(Comparator.comparingDouble(r->r.x()[f]));int lp=0;for(int i=1;i<n;i++){lp+=sorted.get(i-1).label();double a=sorted.get(i-1).x()[f],b=sorted.get(i).x()[f];if(i<minLeaf||n-i<minLeaf||a==b)continue;double gain=base-(i*gini(lp,i)+(n-i)*gini(p-lp,n-i))/n;if(gain>best.gain()+1e-12)best=new Decision(f,a+(b-a)/2,gain);}}return best;}
 public Node createTree(List<DataTable.Record> rows,int depth){int p=rows.stream().mapToInt(DataTable.Record::label).sum(),n=rows.size(),majority=p*2>n?1:0;if(depth>=maxDepth||n<2*minLeaf||p==0||p==n)return new Node(-1,0,majority,null,null);Decision d=decisionMaker(rows);if(d.feature()<0)return new Node(-1,0,majority,null,null);List<DataTable.Record> l=new ArrayList<>(),r=new ArrayList<>();for(var row:rows)(row.x()[d.feature()]<=d.threshold()?l:r).add(row);return new Node(d.feature(),d.threshold(),majority,createTree(l,depth+1),createTree(r,depth+1));}
 public void train(List<DataTable.Record> rows){root=createTree(rows,0);}public int predict(double[] x){return root.predict(x);}
}
