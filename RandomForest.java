import java.util.*;
public class RandomForest {
 private final List<DecisionTree> trees=new ArrayList<>();
 public static List<DataTable.Record> bootstrap(List<DataTable.Record> rows,Random r){List<DataTable.Record> sample=new ArrayList<>();for(int i=0;i<rows.size();i++)sample.add(rows.get(r.nextInt(rows.size())));return sample;}
 public void train(DataTable table,int count,long seed){if(count<1||table.rows.isEmpty())throw new IllegalArgumentException();trees.clear();Random r=new Random(seed);for(int i=0;i<count;i++){DecisionTree t=new DecisionTree(new Random(r.nextLong()),12,5);t.train(bootstrap(table.rows,r));trees.add(t);}}
 public int votes(double[] x){if(trees.isEmpty())throw new IllegalStateException("Not trained");return trees.stream().mapToInt(t->t.predict(x)).sum();}public int predict(double[] x){return votes(x)*2>trees.size()?1:0;}public int size(){return trees.size();}
}
