package org.hcc.nextai;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AgentPanelTests {
 private ConsumerRoutes.Opinion opinion(String route,String label){
  return new ConsumerRoutes.Opinion(route,"model-"+route,"connection-"+route,label,"synthetic");
 }
 @Test void unanimityIsARecommendationAndNeverAnApproval(){
  var report=ConsumerRoutes.tally(List.of(opinion("one","PROCEED"),opinion("two","PROCEED")));
  assertEquals("AGREEMENT",report.outcome());
  assertEquals("PROCEED",report.recommendation());
  assertTrue(report.requiresHumanReview());
  assertFalse(report.verified());
  assertTrue(report.executedActions().isEmpty());
 }
 @Test void aDisagreementOrMissingVoteIsNotConsensus(){
  var one=opinion("one","PROCEED");
  var conflict=ConsumerRoutes.tally(List.of(one,opinion("two","REVISE")));
  assertEquals("DISAGREEMENT",conflict.outcome());assertEquals("",conflict.recommendation());
  var incomplete=ConsumerRoutes.tally(List.of(one,opinion("two","UNAVAILABLE")));
  assertEquals("INCOMPLETE",incomplete.outcome());assertEquals("",incomplete.recommendation());
 }
}
