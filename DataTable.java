import java.util.*;
import java.nio.file.*;
public class DataTable {
 public static final String[] FEATURES={"annual_income","credit_score","current_debt","debt_to_income_ratio","payment_to_income_ratio","savings_assets","credit_history_years","defaults_on_file","delinquencies_last_2yrs","derogatory_marks"};
 public record Record(double[] x,int label) {}
 public final List<Record> rows;
 public DataTable(List<Record> rows){this.rows=new ArrayList<>(rows);}
 public static DataTable load(Path path)throws Exception{
  List<String> lines=Files.readAllLines(path); List<String> h=Arrays.asList(lines.get(0).split(",",-1)); List<Record> out=new ArrayList<>();
  for(String line:lines.subList(1,lines.size())){String[] a=line.split(",",-1); if(!a[h.indexOf("product_type")].equals("Credit Card"))continue; String y=a[h.indexOf("loan_status")]; if(!y.equals("0")&&!y.equals("1"))continue; double[] x=new double[FEATURES.length]; for(int j=0;j<x.length;j++){String v=a[h.indexOf(FEATURES[j])].trim(); x[j]=v.isEmpty()||v.equalsIgnoreCase("NA")||v.equalsIgnoreCase("null")?Double.NaN:Double.parseDouble(v);}out.add(new Record(x,Integer.parseInt(y)));}return new DataTable(out);
 }
 public double[] medians(){double[] m=new double[FEATURES.length];for(int j=0;j<m.length;j++){final int k=j;double[] a=rows.stream().filter(r->r.label==1).mapToDouble(r->r.x[k]).filter(Double::isFinite).sorted().toArray();if(a.length==0)throw new IllegalArgumentException("No approved values for "+FEATURES[j]);m[j]=a.length%2==1?a[a.length/2]:(a[a.length/2-1]+a[a.length/2])/2;}return m;}
 public DataTable impute(double[] m){List<Record> out=new ArrayList<>();for(Record r:rows){double[] x=r.x.clone();for(int j=0;j<x.length;j++)if(!Double.isFinite(x[j]))x[j]=m[j];out.add(new Record(x,r.label));}return new DataTable(out);}
 public static DataTable imputeMissingValues(DataTable training,DataTable testing){return testing.impute(training.medians());}
}
