package com.easadv.enterpriseorderplatform.customers.domain;
import java.util.Objects;
public final class CustomerTaxIdentifier {
 private CustomerTaxIdentifier() {}
 public static String normalizeAndValidate(String value, CustomerType type) {
  Objects.requireNonNull(type,"Customer type is required");
  if(value==null) throw new IllegalArgumentException("Tax identifier is required");
  String normalized=value.replaceAll("\\D","");
  boolean valid=type==CustomerType.INDIVIDUAL?isValidCpf(normalized):isValidCnpj(normalized);
  if(!valid) throw new IllegalArgumentException("Tax identifier is invalid for customer type");
  return normalized;
 }
 static boolean isValidCpf(String v) {
  if(v==null||!v.matches("\\d{11}")||allEqual(v)) return false;
  int a=cpfDigit(v.substring(0,9),10), b=cpfDigit(v.substring(0,9)+a,11);
  return v.charAt(9)-'0'==a&&v.charAt(10)-'0'==b;
 }
 private static int cpfDigit(String v,int weight) {
  int sum=0; for(int i=0;i<v.length();i++) sum+=(v.charAt(i)-'0')*(weight-i);
  int r=sum%11; return r<2?0:11-r;
 }
 static boolean isValidCnpj(String v) {
  if(v==null||!v.matches("\\d{14}")||allEqual(v)) return false;
  int a=cnpjDigit(v.substring(0,12),new int[]{5,4,3,2,9,8,7,6,5,4,3,2});
  int b=cnpjDigit(v.substring(0,12)+a,new int[]{6,5,4,3,2,9,8,7,6,5,4,3,2});
  return v.charAt(12)-'0'==a&&v.charAt(13)-'0'==b;
 }
 private static int cnpjDigit(String v,int[] weights) {
  int sum=0; for(int i=0;i<weights.length;i++) sum+=(v.charAt(i)-'0')*weights[i];
  int r=sum%11; return r<2?0:11-r;
 }
 private static boolean allEqual(String v) { return v.chars().distinct().count()==1; }
}
